// corpus <dir>...: formats every Kotlin file with the defaults and at width 60, and formats each output again.
use kotlinformat::{
    config::Config,
    failure::Failure,
    format::{format, format_with_diagnostics},
};
use std::{
    collections::HashMap,
    fs,
    panic::{AssertUnwindSafe, catch_unwind},
    path::{Path, PathBuf},
    process::exit,
};
fn walk(dir: &Path, files: &mut Vec<PathBuf>) {
    for entry in fs::read_dir(dir).unwrap() {
        let entry = entry.unwrap();
        let (path, name) = (entry.path(), entry.file_name());
        let kind = entry.file_type().unwrap();
        if kind.is_dir() && name != "build" && !name.to_string_lossy().starts_with('.') {
            walk(&path, files)
        } else if kind.is_file() && path.extension().is_some_and(|x| x == "kt" || x == "kts") {
            files.push(path)
        }
    }
}
fn main() {
    let mut files = vec![];
    for dir in std::env::args_os().skip(1) {
        walk(Path::new(&dir), &mut files)
    }
    files.sort();
    let mut bump = bumpalo::Bump::new();
    let mut fallbacks: HashMap<String, usize> = HashMap::new();
    let (mut unparseable, mut failures) = (0, 0);
    for max in [120, 60] {
        let cfg = Config {
            max,
            ..Default::default()
        };
        for file in &files {
            let source = fs::read_to_string(file).unwrap();
            let script = file.extension().unwrap() == "kts";
            let result = catch_unwind(AssertUnwindSafe(|| {
                let first = format_with_diagnostics(&source, script, &cfg, &mut bump)?;
                let second = format(&first.text, script, &cfg, &mut bump)?;
                Ok((second == first.text, first.fallbacks))
            }));
            let failure = match result {
                Ok(Ok((true, verbatim))) => {
                    for (_, kind) in verbatim {
                        *fallbacks.entry(format!("{kind:?}")).or_default() += 1
                    }
                    continue;
                }
                Ok(Err(failure @ Failure::Syntax(_))) => {
                    unparseable += 1;
                    println!("unparseable at width {max}: {}:{failure}", file.display());
                    continue;
                }
                Ok(Ok((false, _))) => "not idempotent".into(),
                Ok(Err(failure)) => failure.to_string(),
                Err(_) => "panicked".into(),
            };
            failures += 1;
            println!("FAILED at width {max}: {}: {failure}", file.display())
        }
    }
    let mut fallbacks: Vec<_> = fallbacks.into_iter().collect();
    fallbacks.sort_by_key(|(kind, count)| (std::cmp::Reverse(*count), kind.clone()));
    println!(
        "{} files, {unparseable} unparseable and {failures} failed over both widths",
        files.len()
    );
    println!(
        "Most common verbatim fallbacks: {:?}",
        &fallbacks[..fallbacks.len().min(15)]
    );
    if files.is_empty() || failures > 0 {
        exit(1)
    }
}
