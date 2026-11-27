These encryption vectors contain no user data. They were independently generated
with Python cryptography's Argon2id and AESGCM implementations, following
`nyaterm-core/src/portable_snapshot/encryption.rs`.

- Password (UTF-8): `备份-fixture-password`
- Plaintext: `independent snapshot encryption vector`
- Salt: bytes 0 through 15; nonce: bytes 0 through 11
- GPUI: `NYASNAP\0`, version 2, KDF 1, little-endian costs 19456 / 2 / 1,
  Argon2id v19, 32-byte key, 50-byte header authenticated as AAD
- Legacy: SHA-256 of `nyaterm-cloud-snapshot-v1:` or
  `dragonfly-cloud-snapshot-v1:` followed by the UTF-8 password; no AAD

`NyaBackupDecoderTest` constructs synthetic entity records to exercise the
existing binary JSON reader. The optional local-file test accepts a real backup
via `NYATERM_TEST_BACKUP` and `NYATERM_TEST_PASSWORD`; the file and password must
never be committed.
