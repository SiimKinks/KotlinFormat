use crate::builder::Config;
use sha2::{Digest, Sha256};
use std::{
    collections::HashSet,
    env, fs,
    io::{self, Write},
    path::{Path, PathBuf},
    process,
    time::Duration,
};
const MAX_FILES: usize = 8;
const MAX_ENTRIES: usize = 200_000;
const STALE_TEMPORARY: Duration = Duration::from_secs(60 * 60);
pub type Key = [u8; 32];
pub struct Cache {
    path: PathBuf,
    keys: HashSet<Key>,
}
impl Cache {
    pub fn default_dir() -> Option<PathBuf> {
        let absolute = |variable| {
            env::var_os(variable)
                .map(PathBuf::from)
                .filter(|p| p.is_absolute())
        };
        let base = if cfg!(target_os = "macos") {
            absolute("HOME")?.join("Library/Caches")
        } else if cfg!(windows) {
            absolute("LOCALAPPDATA")?
        } else {
            absolute("XDG_CACHE_HOME").or_else(|| Some(absolute("HOME")?.join(".cache")))?
        };
        Some(base.join("kotlinformat"))
    }
    pub fn open(dir: &Path, formatter: &[u8]) -> Self {
        let path = dir.join(format!("rust-{:x}", Sha256::digest(formatter)));
        let keys = read(&path);
        Self { path, keys }
    }
    pub fn key(cfg: &Config, script: bool, source: &[u8]) -> Key {
        Sha256::new()
            .chain_update(format!("{cfg:?}:{script}"))
            .chain_update(source)
            .finalize()
            .into()
    }
    pub fn contains(&self, key: &Key) -> bool {
        self.keys.contains(key)
    }
    pub fn save(&self, added: &HashSet<Key>) {
        if !added.is_empty() {
            let _ = self.write(added).and_then(|()| self.prune());
        }
    }
    fn write(&self, added: &HashSet<Key>) -> io::Result<()> {
        fs::create_dir_all(self.path.parent().unwrap())?;
        let tmp = self.path.with_extension(format!("tmp-{}", process::id()));
        let mut file = io::BufWriter::new(fs::File::create_new(&tmp)?);
        let stored = read(&self.path);
        let keys = added.iter().chain(stored.difference(added));
        for key in keys.take(MAX_ENTRIES) {
            file.write_all(key)?
        }
        file.flush()?;
        drop(file);
        fs::rename(tmp, &self.path)
    }
    fn prune(&self) -> io::Result<()> {
        let mut others = vec![];
        for entry in fs::read_dir(self.path.parent().unwrap())? {
            let entry = entry?;
            let name = entry.file_name();
            let Some((_, extension)) = name
                .to_str()
                .and_then(|n| n.strip_prefix("rust-"))
                .map(|n| n.split_once('.').unwrap_or((n, "")))
                .filter(|(hash, _)| hash.len() == 64)
                .filter(|(hash, _)| hash.bytes().all(|b| b.is_ascii_hexdigit()))
            else {
                continue;
            };
            let modified = entry.metadata()?.modified()?;
            if extension.is_empty() && entry.path() != self.path {
                others.push((modified, entry.path()))
            } else if extension.starts_with("tmp-")
                && modified.elapsed().is_ok_and(|age| age > STALE_TEMPORARY)
            {
                fs::remove_file(entry.path())?
            }
        }
        others.sort_unstable_by(|a, b| b.cmp(a));
        for (_, path) in others.iter().skip(MAX_FILES - 1) {
            fs::remove_file(path)?
        }
        Ok(())
    }
}
fn read(path: &Path) -> HashSet<Key> {
    let bytes = fs::read(path).unwrap_or_default();
    bytes.as_chunks().0.iter().copied().collect()
}
