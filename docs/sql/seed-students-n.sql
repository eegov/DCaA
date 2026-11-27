-- Данные для замера (docs/perf.md): N студентов, N задаётся переменной psql n.
-- Те же поля, что в seed-students.sql, но номера зачёток PERF-*, чтобы не смешивать с демонстрационными.
-- Запуск: psql -U students -d students -v n=10000 -f seed-students-n.sql
-- Удалить: DELETE FROM students WHERE record_book_number LIKE 'PERF-%';
INSERT INTO students (record_book_number, last_name, first_name, middle_name, group_name, course, status)
SELECT 'PERF-' || g,
       (ARRAY['Иванов', 'Петров', 'Сидоров', 'Смирнов', 'Кузнецов', 'Попов', 'Соколов'])[1 + g % 7],
       (ARRAY['Иван', 'Пётр', 'Анна', 'Мария', 'Олег'])[1 + g % 5],
       NULL,
       (ARRAY['ПИбд', 'ИСЭбд', 'УПАС', 'ИВТАСбд'])[1 + g % 4] || '-' || (1 + g / 4 % 6) || (1 + g / 24 % 3),
       1 + g / 4 % 6,
       CASE WHEN g % 10 = 0 THEN 'EXPELLED' ELSE 'ACTIVE' END
FROM generate_series(1, :n) AS g;
