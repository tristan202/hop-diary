-- Hop Diary 2.0 -> 2.1: import once in phpMyAdmin, in the database Hop Diary already uses.
ALTER TABLE users ADD COLUMN can_proxy INT NOT NULL DEFAULT 0;
