package ru.dcaa.students.student;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import ru.dcaa.students.PostgresTestConfiguration;

/**
 * Сценарий «Отчисление во время редактирования»: две транзакции в порядке, при котором без блокировки строки
 * отчисление терялось. Редактирование прочитало ACTIVE и стоит на паузе, в это время приходит отчисление.
 * С блокировкой отчисление ждёт коммита редактирования и итоговый статус EXPELLED. Без неё отчисление
 * успевает закоммитить EXPELLED, а редактирование пишет все столбцы и возвращает ACTIVE.
 */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
class ConcurrentExpelIT {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    @MockitoSpyBean
    StudentRepository repository;

    @Autowired
    StudentService service;

    @Autowired
    JdbcTemplate jdbc;

    final ExecutorService threads = Executors.newFixedThreadPool(2);

    @BeforeEach
    void cleanTable() {
        jdbc.execute("TRUNCATE students RESTART IDENTITY");
    }

    @AfterEach
    void stopThreads() {
        threads.shutdownNow();
    }

    @Test
    void expelDuringEditEndsExpelled() throws Exception {
        long id = service.admit(new AdmitStudentRequest(personalData("Иванов"), 4)).getId();
        CountDownLatch editorHasRead = new CountDownLatch(1);
        CountDownLatch releaseEditor = new CountDownLatch(1);
        pauseEditorAfterRead(editorHasRead, releaseEditor);

        Future<Student> edit = threads.submit(() -> {
            Thread.currentThread().setName("editor");
            return service.update(id, personalData("Петров"));
        });
        assertThat(editorHasRead.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)).isTrue();

        Future<Student> expel = threads.submit(() -> service.expel(id));
        // С блокировкой отчисление встаёт в очередь за редактированием, без неё успевает завершиться.
        await().atMost(TIMEOUT).until(() -> expel.isDone() || waitingOnRowLock() > 0);
        releaseEditor.countDown();

        assertThat(edit.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getLastName()).isEqualTo("Петров");
        assertThat(expel.get(TIMEOUT.toSeconds(), TimeUnit.SECONDS).getStatus()).isEqualTo(StudentStatus.EXPELLED);
        assertThat(jdbc.queryForMap("select status, last_name from students where id = ?", id))
                .containsEntry("status", "EXPELLED")
                .containsEntry("last_name", "Петров");
    }

    /**
     * Поток editor после чтения студента ждёт сигнала теста; остальные вызовы идут без паузы.
     * Репозиторий Spring Data это JDK-прокси, поэтому шпион передаёт вызов настоящему репозиторию
     * через свой ответ по умолчанию, а не через callRealMethod.
     */
    private void pauseEditorAfterRead(CountDownLatch editorHasRead, CountDownLatch releaseEditor) {
        doAnswer(invocation -> {
            Object student = mockingDetails(repository).getMockCreationSettings().getDefaultAnswer().answer(invocation);
            if (Thread.currentThread().getName().equals("editor")) {
                editorHasRead.countDown();
                if (!releaseEditor.await(TIMEOUT.toSeconds(), TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Тест не отпустил редактирование: порядок транзакций не выстроен");
                }
            }
            return student;
        }).when(repository).findForUpdateById(anyLong());
    }

    private int waitingOnRowLock() {
        return jdbc.queryForObject(
                "select count(*) from pg_stat_activity where datname = current_database() and wait_event_type = 'Lock'",
                Integer.class);
    }

    private static PersonalData personalData(String lastName) {
        return new PersonalData("100", lastName, "Иван", null, "ПИбд-41");
    }
}
