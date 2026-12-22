use kotlinformat::{
    builder::Config,
    cache::{Cache, Key},
};
use std::{
    collections::HashSet,
    fs,
    path::PathBuf,
    time::{Duration, SystemTime},
};

struct Directory(PathBuf);
impl Directory {
    fn new(name: &str) -> Self {
        let dir = std::env::temp_dir().join(format!("kf-{}-cache-{name}", std::process::id()));
        fs::create_dir(&dir).unwrap();
        Self(dir)
    }
    fn open(&self) -> Cache {
        Cache::open(&self.0, b"test")
    }
    fn files(&self) -> Vec<PathBuf> {
        fs::read_dir(&self.0)
            .unwrap()
            .map(|entry| entry.unwrap().path())
            .collect()
    }
}
impl Drop for Directory {
    fn drop(&mut self) {
        fs::remove_dir_all(&self.0).unwrap()
    }
}
fn key(source: &str) -> Key {
    Cache::key(&Config::default(), false, source.as_bytes())
}
fn known(cache: &Cache) -> [bool; 2] {
    ["a", "b"].map(|source| cache.contains(&key(source)))
}
fn added(source: &str) -> HashSet<Key> {
    HashSet::from([key(source)])
}

#[test]
fn knows_only_what_was_added_also_in_a_later_run() {
    let dir = Directory::new("known");
    let first = dir.open();
    let before = known(&first);
    first.save(&added("a"));
    assert_eq!([before, known(&dir.open())], [[false; 2], [true, false]]);
}

#[test]
fn options_scripts_and_formatters_have_entries_of_their_own() {
    let dir = Directory::new("options");
    dir.open().save(&added("a"));
    let wide = Config {
        max: 100,
        ..Default::default()
    };
    let cache = dir.open();
    assert_eq!(
        [
            cache.contains(&key("a")),
            cache.contains(&Cache::key(&wide, false, b"a")),
            cache.contains(&Cache::key(&Config::default(), true, b"a")),
            Cache::open(&dir.0, b"other").contains(&key("a")),
        ],
        [true, false, false, false]
    );
}

#[test]
fn a_damaged_file_never_adds_entries_and_later_runs_repair_it() {
    let dir = Directory::new("damaged");
    dir.open().save(&added("a"));
    let file = dir.files().remove(0);
    let valid = fs::read(&file).unwrap();
    let shifted = [&[0], &valid[..]].concat();
    for (label, bytes) in [
        ("empty", &[][..]),
        ("truncated", &valid[..valid.len() - 1]),
        ("shifted", &shifted),
        ("foreign", b"not a cache"),
    ] {
        fs::write(&file, bytes).unwrap();
        let damaged = dir.open();
        let before = known(&damaged);
        damaged.save(&added("b"));
        assert_eq!(
            [before, known(&dir.open())],
            [[false; 2], [false, true]],
            "{label}"
        );
    }
}

#[test]
fn a_run_that_adds_nothing_writes_nothing() {
    let dir = Directory::new("nothing");
    dir.open().save(&HashSet::new());
    assert_eq!(dir.files(), Vec::<PathBuf>::new());
}

#[test]
fn a_directory_that_cannot_be_written_is_ignored() {
    let dir = Directory::new("blocked");
    let blocked = dir.0.join("file");
    fs::write(&blocked, "").unwrap();
    Cache::open(&blocked, b"test").save(&added("a"));
    assert_eq!(known(&Cache::open(&blocked, b"test")), [false; 2]);
}

#[test]
fn runs_that_save_at_once_keep_each_others_entries() {
    let dir = Directory::new("merge");
    let (first, second) = (dir.open(), dir.open());
    first.save(&added("a"));
    second.save(&added("b"));
    assert_eq!(known(&dir.open()), [true; 2]);
}

#[test]
fn only_the_most_recent_formatters_keep_their_files() {
    let dir = Directory::new("prune");
    let now = SystemTime::now();
    let age = |path: &PathBuf, minutes: u64| {
        let file = fs::File::options().write(true).open(path).unwrap();
        file.set_modified(now - Duration::from_secs(minutes * 60))
            .unwrap()
    };
    let hash = "0".repeat(64);
    let stale = dir.0.join(format!("rust-{hash}.tmp-1"));
    let recent = dir.0.join(format!("rust-{hash}.tmp-2"));
    let foreign: Vec<_> = (0..10)
        .map(|i| dir.0.join(format!("rust-notes-{i}")))
        .collect();
    for path in foreign.iter().chain([&stale, &recent]) {
        fs::write(path, "").unwrap();
        age(path, 120)
    }
    age(&recent, 1);
    let formatters: Vec<_> = (0..10).map(|i| format!("formatter {i}")).collect();
    for (i, formatter) in formatters.iter().enumerate() {
        let before = dir.files();
        Cache::open(&dir.0, formatter.as_bytes()).save(&added("a"));
        let written = dir.files().into_iter().find(|p| !before.contains(p));
        age(&written.unwrap(), 20 - i as u64)
    }
    let kept: Vec<_> = formatters
        .iter()
        .map(|formatter| known(&Cache::open(&dir.0, formatter.as_bytes()))[0])
        .collect();
    assert_eq!(
        (
            kept,
            foreign.iter().all(|p| p.exists()),
            stale.exists(),
            recent.exists()
        ),
        ([vec![false; 2], vec![true; 8]].concat(), true, false, true)
    );
}
