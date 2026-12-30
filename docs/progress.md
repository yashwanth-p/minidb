# Progress

What is done and what is pending, phase by phase. Updated with each piece of work.

BYOD is Build Your Own Database. DI is Database Internals.

## Phase 0: Foundations (in progress)

### Reading

- [x] BYOD 00 and 01
- [ ] BYOD 02
- [x] DI chapter 1
- [x] DI chapter 3, Checksumming
- [x] DI chapter 7, Bitcask
- [x] Quiz on the reading

### Warm-up log

- [x] Piece 1, written: append records and read them back, with tests
- [ ] Piece 1, reviewed by Yashwanth
- [ ] Piece 2: recovery, which cuts off a torn last record on startup
- [ ] Piece 3: `get(key)`, using an in-memory index rebuilt from the log on startup
- [ ] Piece 4: file access behind an interface, so a test can drop writes that were not forced
- [ ] Break it: kill the process mid-write, cut the file mid-record, flip a byte
      (tests already cover the flipped byte)

### Project setup

- [x] Maven project with JUnit
- [x] First git commit
- [ ] CI
- [ ] JMH benchmarks

### Exit check

- [ ] Explain exactly which writes survive a process crash, and which survive a power cut

### Decisions

| Question | Current choice | Status |
| --- | --- | --- |
| Record layout | crc 4, type 1, keyLen 4, valueLen 4, key, value | Starting point, open to change |
| Telling a delete from an empty value | The type byte | Starting point, open to change |
| Size limits | Key 1 KiB, value 1 MiB | Starting point, open to change |
| When to force to disk | After every append | Starting point, open to change |
| Damaged record with good ones after it | Stop with an error | Yashwanth to decide before piece 2 |

## Phase 1: B+tree storage engine

- [ ] Not started

## Phase 2: Go deeper on the same engine

- [ ] Not started

## Phase 3: LSM engine

- [ ] Not started

## Phase 4: Query execution

- [ ] Not started

## Phase 5: Distributed (optional)

- [ ] Not started
