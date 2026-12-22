use bumpalo::Bump;
use kotlinformat::{
    config::{Lookup, Settings},
    format::{Failure, format},
};
use sha2::{Digest, Sha256};
use std::{
    collections::{BTreeSet, HashSet},
    env, fs,
    io::{self, Write},
    path::{Component, Path, PathBuf},
    process::ExitCode,
    sync::{
        Arc,
        atomic::{AtomicUsize, Ordering},
    },
    thread,
};
const HELP: &str = "Usage: kotlinformat [--check] [--no-cache | --cache-dir DIR] PATH...
       kotlinformat [--stdin-name PATH] -
       kotlinformat --version | --help";
const STACK: usize = 16 * 1024 * 1024;
type Key = [u8; 32];
struct Cache {
    path: PathBuf,
    keys: HashSet<Key>,
}
impl Cache {
    fn load(dir: Option<PathBuf>) -> Option<Self> {
        let dir = dir.or_else(|| {
            if cfg!(target_os = "macos") {
                Some(PathBuf::from(env::var_os("HOME")?).join("Library/Caches/kotlinformat"))
            } else if cfg!(windows) {
                Some(PathBuf::from(env::var_os("LOCALAPPDATA")?).join("kotlinformat"))
            } else {
                Some(
                    env::var_os("XDG_CACHE_HOME")
                        .map(PathBuf::from)
                        .or_else(|| Some(PathBuf::from(env::var_os("HOME")?).join(".cache")))?
                        .join("kotlinformat"),
                )
            }
        })?;
        let hash = Sha256::digest(fs::read(env::current_exe().ok()?).ok()?);
        let path = dir.join(format!("rust-{hash:x}"));
        let keys = fs::read(&path)
            .unwrap_or_default()
            .as_chunks::<32>()
            .0
            .iter()
            .copied()
            .collect();
        Some(Self { path, keys })
    }
    fn store(&self, added: HashSet<Key>) -> io::Result<()> {
        if added.is_empty() {
            return Ok(());
        }
        fs::create_dir_all(self.path.parent().unwrap())?;
        let tmp = self
            .path
            .with_extension(format!("tmp-{}", std::process::id()));
        let mut file = io::BufWriter::new(fs::File::create_new(&tmp)?);
        for k in self.keys.union(&added) {
            file.write_all(k)?
        }
        file.flush()?;
        drop(file);
        fs::rename(tmp, &self.path)
    }
}
fn walk(
    path: &Path,
    files: &mut BTreeSet<PathBuf>,
    stack: &mut HashSet<PathBuf>,
) -> io::Result<()> {
    if path.metadata()?.is_file() {
        if path.extension().is_some_and(|x| x == "kt" || x == "kts") {
            files.insert(path.into());
        }
        return Ok(());
    }
    let real = path.canonicalize()?;
    if !stack.insert(real.clone()) {
        return Ok(());
    }
    for entry in fs::read_dir(path)? {
        let entry = entry?;
        let name = entry.file_name();
        let mut kind = entry.file_type()?;
        if kind.is_symlink() {
            let Ok(target) = entry.path().metadata() else {
                continue;
            };
            kind = target.file_type()
        }
        let dir = kind.is_dir();
        if dir && (name == "build" || name.to_string_lossy().starts_with('.')) {
            continue;
        }
        if dir {
            walk(&entry.path(), files, stack)?
        } else if kind.is_file()
            && entry
                .path()
                .extension()
                .is_some_and(|x| x == "kt" || x == "kts")
        {
            files.insert(entry.path());
        }
    }
    stack.remove(&real);
    Ok(())
}
fn normalize(path: &Path) -> PathBuf {
    let mut normal = PathBuf::new();
    for part in path.components() {
        match part {
            Component::ParentDir => {
                normal.pop();
            }
            Component::CurDir => (),
            part => normal.push(part),
        }
    }
    normal
}
struct Job {
    path: PathBuf,
    settings: Arc<Settings>,
    script: bool,
}
impl Job {
    fn new(path: PathBuf, lookup: &mut Lookup) -> Result<Option<Self>, String> {
        let abs = normalize(&std::path::absolute(&path).map_err(|e| e.to_string())?);
        let settings = lookup.find(abs.parent().ok_or("missing parent")?)?;
        let script = path.extension().is_some_and(|x| x == "kts");
        Ok(settings.includes(&abs).then_some(Self {
            path,
            settings,
            script,
        }))
    }
    fn run(&self, bump: &mut Bump, cache: Option<&Cache>, check: bool) -> Result<Outcome, Failure> {
        let input = fs::read_to_string(&self.path).map_err(|e| e.to_string())?;
        let key = cache.map(|_| {
            Sha256::new()
                .chain_update(format!("{:?}:{}", self.settings.cfg, self.script))
                .chain_update(input.as_bytes())
                .finalize()
                .into()
        });
        if let (Some(c), Some(k)) = (cache, key)
            && c.keys.contains(&k)
        {
            return Ok(Outcome::Clean(None));
        }
        let out = format(&input, self.script, &self.settings.cfg, bump)?;
        if input == out {
            return Ok(Outcome::Clean(key));
        }
        if !check {
            if fs::read(&self.path).map_err(|e| e.to_string())? != input.as_bytes() {
                return Err("file changed while formatting".to_string().into());
            }
            fs::write(&self.path, out).map_err(|e| e.to_string())?
        }
        Ok(Outcome::Changed)
    }
}
enum Outcome {
    Clean(Option<Key>),
    Changed,
}
fn run() -> Result<u8, String> {
    let mut args = env::args().skip(1);
    let mut paths = vec![];
    let mut check = false;
    let mut stdin = None;
    let mut dir = None;
    let mut cache = true;
    while let Some(arg) = args.next() {
        match arg.as_str() {
            "--help" => {
                println!("{HELP}");
                return Ok(0);
            }
            "--version" => {
                println!("kotlinformat {}", env!("CARGO_PKG_VERSION"));
                return Ok(0);
            }
            "--no-cache" => cache = false,
            "--cache-dir" => dir = Some(PathBuf::from(args.next().ok_or(HELP)?)),
            "--stdin-name" => stdin = Some(args.next().ok_or(HELP)?),
            "--check" => check = true,
            "-" => paths.push(arg),
            _ if arg.starts_with('-') => return Err(HELP.into()),
            _ => paths.push(arg),
        }
    }
    let mut lookup = Lookup::default();
    if paths == ["-"] && !check {
        let display = stdin.as_deref().unwrap_or("<stdin>");
        let input = io::read_to_string(io::stdin()).map_err(|e| e.to_string())?;
        let job = match &stdin {
            Some(name) => Job::new(name.into(), &mut lookup)?,
            None => Some(Job {
                path: display.into(),
                settings: lookup.find(&env::current_dir().map_err(|e| e.to_string())?)?,
                script: false,
            }),
        };
        let out = match job {
            Some(job) => format(&input, job.script, &job.settings.cfg, &mut Bump::new())
                .map_err(|e| format!("{display}:{e}"))?,
            None => input,
        };
        io::stdout()
            .write_all(out.as_bytes())
            .map_err(|e| e.to_string())?;
        return Ok(0);
    }
    if paths.is_empty() || stdin.is_some() || paths.iter().any(|p| p == "-") {
        return Err(HELP.into());
    }
    let mut files = BTreeSet::new();
    for path in &paths {
        walk(Path::new(path), &mut files, &mut HashSet::new())
            .map_err(|e| format!("{path}: {e}"))?
    }
    let mut jobs = vec![];
    for file in files {
        if let Some(job) = Job::new(file, &mut lookup)? {
            jobs.push(job)
        }
    }
    let cache = if cache { Cache::load(dir) } else { None };
    let next = AtomicUsize::new(0);
    let workers = thread::available_parallelism()
        .map_or(1, usize::from)
        .min(jobs.len());
    let mut results = thread::scope(|scope| {
        let mut handles = vec![];
        for _ in 0..workers {
            handles.push(
                thread::Builder::new()
                    .stack_size(STACK)
                    .spawn_scoped(scope, || {
                        let mut bump = Bump::new();
                        let mut results = vec![];
                        loop {
                            let i = next.fetch_add(1, Ordering::Relaxed);
                            let Some(job) = jobs.get(i) else { break };
                            let result =
                                std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
                                    job.run(&mut bump, cache.as_ref(), check)
                                }))
                                .unwrap_or_else(|_| {
                                    Err(Failure::Internal("formatter panicked".into()))
                                });
                            results.push((i, result))
                        }
                        results
                    })
                    .map_err(|e| e.to_string())?,
            )
        }
        let mut results = vec![];
        for handle in handles {
            results.extend(handle.join().map_err(|_| "worker failed")?)
        }
        Ok::<_, String>(results)
    })?;
    results.sort_unstable_by_key(|r| r.0);
    let mut added = HashSet::new();
    let (mut changed, mut warnings, mut failed) = (0, 0, false);
    for (i, result) in results {
        let p = jobs[i].path.display();
        match result {
            Ok(Outcome::Clean(Some(k))) => {
                added.insert(k);
            }
            Ok(Outcome::Clean(None)) => (),
            Ok(Outcome::Changed) => {
                if check {
                    println!("{p}");
                    changed += 1
                }
            }
            Err(Failure::Syntax(m)) => {
                warnings += 1;
                eprintln!(
                    "{p}:{}: warning: unexpected syntax",
                    m.trim_end_matches(": unexpected syntax")
                )
            }
            Err(Failure::Internal(m)) => {
                failed = true;
                eprintln!("{p}: {m}")
            }
        }
    }
    if let Some(c) = cache {
        let _ = c.store(added);
    }
    if warnings > 0 {
        let count = if warnings == 1 {
            "1 file does not parse as Kotlin 2.5.0 and was".into()
        } else {
            format!("{warnings} files do not parse as Kotlin 2.5.0 and were")
        };
        eprintln!(
            "{count} left unchanged. If newer syntax is the reason, a newer kotlinformat may read it."
        )
    }
    if changed > 0 {
        let count = if changed == 1 {
            "1 file needs".into()
        } else {
            format!("{changed} files need")
        };
        eprintln!(
            "{count} formatting. To fix, run: kotlinformat {}",
            paths.join(" ")
        )
    }
    Ok(if failed {
        2
    } else if changed > 0 {
        1
    } else {
        0
    })
}
fn main() -> ExitCode {
    match thread::Builder::new()
        .stack_size(STACK)
        .spawn(run)
        .map_err(|e| e.to_string())
        .and_then(|h| h.join().map_err(|_| "internal error".to_string()))
        .and_then(|r| r)
    {
        Ok(code) => ExitCode::from(code),
        Err(e) => {
            eprintln!("{e}");
            ExitCode::from(2)
        }
    }
}
