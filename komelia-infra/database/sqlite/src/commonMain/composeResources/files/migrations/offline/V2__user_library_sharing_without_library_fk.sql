-- USER_LIBRARY_SHARING keeps the server side list of libraries shared with the user (KomgaUser.sharedLibrariesIds).
-- Most of those libraries are never downloaded, so the foreign key to LIBRARY made every user save fail with
-- SQLITE_CONSTRAINT_FOREIGNKEY (online login and book download) and blocked deleting a downloaded library.
-- SQLite can't drop a constraint: the table is recreated without the library_id foreign key, rows are kept.
CREATE TABLE USER_LIBRARY_SHARING_NEW
(
    user_id    TEXT NOT NULL,
    library_id TEXT NOT NULL,
    PRIMARY KEY (user_id, library_id),
    FOREIGN KEY (user_id) REFERENCES USER (id)
);

INSERT INTO USER_LIBRARY_SHARING_NEW (user_id, library_id)
SELECT user_id, library_id
FROM USER_LIBRARY_SHARING;

DROP TABLE USER_LIBRARY_SHARING;

ALTER TABLE USER_LIBRARY_SHARING_NEW RENAME TO USER_LIBRARY_SHARING;
