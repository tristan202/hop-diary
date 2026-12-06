-- Hop Diary 2.1 -> 2.2: import once in phpMyAdmin, in the database Hop Diary already uses.
-- (Not needed if the 2.2 files are already uploaded and the site has been opened once: the server adds the columns itself.)
ALTER TABLE tastings ADD COLUMN tags VARCHAR(500) NOT NULL DEFAULT '';
ALTER TABLE tastings ADD COLUMN buy_again INT NULL;
