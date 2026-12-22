use bumpalo::Bump;
use kotlinformat::{
    cache::{Cache, Key},
    config::{Lookup, Settings},
    format::{Failure, format},
};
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
const USAGE: &str = "Usage: kotlinformat [--check] <path>...
       kotlinformat [--stdin-name <path>] -     (format stdin to stdout)

Formats .kt and .kts files in place. Directories are searched recursively, skipping hidden and build directories.
  --check               Do not write files. List files that need formatting and exit with status 1 if there are any.
  --stdin-name <path>   Format stdin as the file at <path>, which need not exist: a .kts path is formatted as a
                        script, the config file for that path applies, and if it excludes the file, stdin is printed
                        unchanged. Errors name this path.
  --cache-dir <dir>     Keep the cache of files known to be formatted in <dir> instead of the user's cache directory.
  --no-cache            Format every file, without reading or writing the cache.
  --version             Print the formatter version.
  --help                Print this message.

Options come from the nearest .kotlinformat file in a file's directory or its parents, looking no further up than the
root of the Git repository. Files it excludes are skipped, also when a path names them. Without --stdin-name, stdin is
formatted as a .kt file with the config file for the current directory. Without a config file, the defaults apply.

Files that don't parse, because of a syntax error or syntax newer than the formatter knows, are left unchanged with a
warning. Stdin that doesn't parse is an error.

Exit status: 0 on success, 1 when --check finds files that need formatting, 2 on any error.";
const STACK: usize = 16 * 1024 * 1024;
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
        let input = match fs::read_to_string(&self.path) {
            Ok(input) => input,
            Err(e) => return Ok(Outcome::Failed(format!("Cannot read the file: {e}"))),
        };
        let key = cache.map(|_| Cache::key(&self.settings.cfg, self.script, input.as_bytes()));
        if let (Some(c), Some(k)) = (cache, key)
            && c.contains(&k)
        {
            return Ok(Outcome::Clean(None));
        }
        let out = format(&input, self.script, &self.settings.cfg, bump)?;
        if input == out {
            return Ok(Outcome::Clean(key));
        }
        if !check {
            if fs::read(&self.path).ok().as_deref() != Some(input.as_bytes()) {
                return Ok(Outcome::Failed(
                    "The file changed while it was being formatted".into(),
                ));
            }
            if let Err(e) = fs::write(&self.path, out) {
                return Ok(Outcome::Failed(format!("Cannot write the file: {e}")));
            }
        }
        Ok(Outcome::Changed)
    }
}
enum Outcome {
    Clean(Option<Key>),
    Changed,
    Failed(String),
}
fn run() -> Result<u8, String> {
    let mut args = env::args().skip(1);
    let mut paths = vec![];
    let mut check = false;
    let mut stdin = None;
    let mut dir = None;
    let mut cache = true;
    let value = |arg: Option<String>| arg.filter(|a| !a.is_empty()).ok_or(USAGE);
    while let Some(arg) = args.next() {
        match arg.as_str() {
            "--help" => {
                println!("{USAGE}");
                return Ok(0);
            }
            "--version" => {
                println!("kotlinformat {}", env!("CARGO_PKG_VERSION"));
                return Ok(0);
            }
            "--no-cache" => cache = false,
            "--cache-dir" => dir = Some(PathBuf::from(value(args.next())?)),
            "--stdin-name" => stdin = Some(value(args.next())?),
            "--check" => check = true,
            "-" => paths.push(arg),
            _ if arg.starts_with('-') => return Err(USAGE.into()),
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
            Some(job) => format(&input, job.script, &job.settings.cfg, &mut Bump::new()).map_err(
                |e| match e {
                    Failure::Syntax(_) => format!("{display}:{e}"),
                    Failure::Internal(_) => format!("{display}: {e}"),
                },
            )?,
            None => input,
        };
        io::stdout()
            .write_all(out.as_bytes())
            .map_err(|e| e.to_string())?;
        return Ok(0);
    }
    if paths.is_empty() || stdin.is_some() || paths.iter().any(|p| p == "-") {
        return Err(USAGE.into());
    }
    let missing: Vec<_> = paths.iter().filter(|p| !Path::new(p).exists()).collect();
    if !missing.is_empty() {
        let messages = missing
            .iter()
            .map(|p| format!("{p}: No such file or directory"));
        return Err(messages.collect::<Vec<_>>().join("\n"));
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
    let cache = cache
        .then(|| dir.or_else(Cache::default_dir))
        .flatten()
        .and_then(|dir| Some(Cache::open(&dir, &fs::read(env::current_exe().ok()?).ok()?)));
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
            Err(e @ Failure::Internal(_)) => {
                failed = true;
                eprintln!("{p}: {e}")
            }
            Ok(Outcome::Failed(m)) => {
                failed = true;
                eprintln!("{p}: {m}")
            }
        }
    }
    if let Some(c) = cache {
        c.save(&added);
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
