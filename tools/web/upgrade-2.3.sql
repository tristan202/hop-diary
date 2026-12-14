-- Hop Diary 2.2 -> 2.3: optional. The server creates this table itself the first time someone uses the AI features.
CREATE TABLE IF NOT EXISTS ai_usage (user_id INT NOT NULL, day CHAR(10) NOT NULL, n INT NOT NULL DEFAULT 0, PRIMARY KEY (user_id, day)) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
