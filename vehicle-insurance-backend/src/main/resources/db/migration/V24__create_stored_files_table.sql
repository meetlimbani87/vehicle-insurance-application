-- Uploaded files kept inside Postgres so they survive hosts with an ephemeral disk.
-- path   : the part of the URL after /uploads/ (e.g. claims/<id>/photos/<uuid>.jpg)
-- kind   : FILE = the (compressed) file itself; TEXT = only the text extracted from a PDF
--          (the PDF itself is not kept)
-- data   : always AES-256-GCM encrypted by FileEncryptionService
CREATE TABLE stored_files (
    path          VARCHAR(500) PRIMARY KEY,
    kind          VARCHAR(10)  NOT NULL CHECK (kind IN ('FILE', 'TEXT')),
    content_type  VARCHAR(100) NOT NULL,
    size_bytes    INTEGER      NOT NULL,
    data          BYTEA        NOT NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT now()
);
