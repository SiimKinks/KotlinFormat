use kotlinformat::{builder::Config, cache::Cache};
use std::{
    collections::HashSet,
    fs,
    io::Write,
    path::PathBuf,
    process::{Command, Stdio},
};
const UNFORMATTED: &str = "val   range = 0..9\n";
const FORMATTED: &str = "val range = 0 .. 9\n";
const TIGHT: &str = "val range = 0..9\n";
const BROKEN: &str = "fun f( {\n}\n";
const FAILING: &str = "fun f() { if (a) while (x()); else y() }\n";
const FAILURE: &str =
    "Internal formatter error, file left unchanged: output does not parse: 2:22: unexpected syntax";
const VERSION: &str = env!("CARGO_PKG_VERSION");
#[derive(Clone, Debug, PartialEq)]
struct Run {
    code: i32,
    out: String,
    err: String,
}
fn run(code: i32, out: impl Into<String>, err: impl Into<String>) -> Run {
    Run {
        code,
        out: out.into(),
        err: err.into(),
    }
}
fn native(path: &str) -> String {
    path.replace('/', std::path::MAIN_SEPARATOR_STR)
}
fn lines(paths: &[&str]) -> String {
    paths.iter().map(|p| native(p) + "\n").collect()
}
struct Project(PathBuf);
impl Project {
    fn new(name: &str) -> Self {
        let temp = std::env::temp_dir();
        #[cfg(unix)]
        let temp = temp.canonicalize().unwrap();
        let dir = temp.join(format!("kf-{}-{name}", std::process::id()));
        fs::create_dir(&dir).unwrap();
        fs::create_dir(dir.join(".git")).unwrap();
        Self(dir)
    }
    fn cli(&self) -> Command {
        let mut cmd = Command::new(env!("CARGO_BIN_EXE_kotlinformat"));
        cmd.current_dir(&self.0).args(["--cache-dir", "cache"]);
        cmd
    }
    fn write(&self, file: &str, s: &str) {
        let path = self.0.join(file);
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, s).unwrap()
    }
    fn run(&self, args: &[&str]) -> Run {
        self.run_with(args, "")
    }
    fn run_with(&self, args: &[&str], stdin: &str) -> Run {
        let mut child = self
            .cli()
            .args(args)
            .stdin(Stdio::piped())
            .stdout(Stdio::piped())
            .stderr(Stdio::piped())
            .spawn()
            .unwrap();
        let written = child.stdin.take().unwrap().write_all(stdin.as_bytes());
        let out = child.wait_with_output().unwrap();
        if !stdin.is_empty() && out.status.success() {
            written.unwrap()
        }
        run(
            out.status.code().unwrap(),
            String::from_utf8(out.stdout).unwrap(),
            String::from_utf8(out.stderr).unwrap(),
        )
    }
    fn read(&self, file: &str) -> String {
        fs::read_to_string(self.0.join(file)).unwrap()
    }
}
impl Drop for Project {
    fn drop(&mut self) {
        fs::remove_dir_all(&self.0).unwrap()
    }
}
#[test]
fn syntax_warnings_do_not_mask_changes_or_get_cached() {
    let p = Project::new("syntax");
    let unknown = "fun example() = ⊛future()\n";
    p.write("Unknown.kt", unknown);
    p.write("Known.kt", "val x=1");
    let result = p.cli().args(["--check", "."]).output().unwrap();
    assert_eq!(result.status.code(), Some(1));
    assert_eq!(
        String::from_utf8_lossy(&result.stdout).trim(),
        std::path::Path::new(".").join("Known.kt").to_string_lossy()
    );
    for args in [vec!["."], vec!["--check", "."], vec!["--check", "."]] {
        let out = p.cli().args(args).output().unwrap();
        let err = String::from_utf8_lossy(&out.stderr);
        assert!(
            out.status.success()
                && err.contains("Unknown.kt:1:17: warning:")
                && err.contains("1 file does not parse"),
            "{err}"
        );
        assert_eq!(
            (p.read("Unknown.kt"), p.read("Known.kt")),
            (unknown.into(), "val x = 1\n".into())
        )
    }
}
#[test]
fn invalid_nested_config_prevents_all_writes() {
    let p = Project::new("config");
    fs::create_dir(p.0.join("sub")).unwrap();
    p.write("A.kt", "val x=1");
    p.write("sub/B.kt", "val b=2");
    p.write("sub/.kotlinformat", "indent = 0");
    let out = p.cli().arg(".").output().unwrap();
    assert_eq!(
        (out.status.code(), p.read("A.kt")),
        (Some(2), "val x=1".into())
    );
}
#[test]
fn paths_are_resolved_before_config_lookup() {
    let p = Project::new("paths");
    fs::create_dir(p.0.join("a")).unwrap();
    fs::create_dir(p.0.join("b")).unwrap();
    p.write("a/.kotlinformat", "indent = 0");
    p.write("b/B.kt", "val b=2");
    #[cfg(unix)]
    std::os::unix::fs::symlink("missing.kt", p.0.join("b/Dangling.kt")).unwrap();
    let out = p.cli().arg("a/../b").output().unwrap();
    assert_eq!(
        (out.status.code(), p.read("b/B.kt")),
        (Some(0), "val b = 2\n".into()),
        "{}",
        String::from_utf8_lossy(&out.stderr)
    );
}
#[test]
fn long_operator_chains_are_formatted_on_a_worker_stack() {
    let p = Project::new("long");
    for op in ["+", "&&", "?:"] {
        let operands = (0..3000).map(|i| format!("a{i}")).collect::<Vec<_>>();
        p.write(
            "Chain.kt",
            &format!("val x = {}", operands.join(&format!(" {op} "))),
        );
        let out = p.cli().args(["--no-cache", "Chain.kt"]).output().unwrap();
        assert!(
            out.status.success() && out.stderr.is_empty() && p.read("Chain.kt").lines().count() > 1,
            "{op}: {:?}",
            String::from_utf8_lossy(&out.stderr)
        );
    }
}

#[test]
fn check_lists_what_a_run_without_it_formats() {
    let p = Project::new("check");
    p.write("src/A.kt", UNFORMATTED);
    p.write("src/B.kt", FORMATTED);
    let check = p.run(&["--check", "src"]);
    let unchanged = p.read("src/A.kt");
    let format = p.run(&["src"]);
    assert_eq!(
        (
            check,
            unchanged.as_str(),
            format,
            [p.read("src/A.kt"), p.read("src/B.kt")],
            p.run(&["--check", "src"]),
        ),
        (
            run(
                1,
                lines(&["src/A.kt"]),
                "1 file needs formatting. To fix, run: kotlinformat src\n"
            ),
            UNFORMATTED,
            run(0, "", ""),
            [FORMATTED.into(), FORMATTED.into()],
            run(0, "", ""),
        )
    );
}
#[test]
fn each_file_uses_the_nearest_config() {
    let p = Project::new("nearest");
    p.write(".kotlinformat", "spaceAroundRanges = false\n");
    p.write("nested/.kotlinformat", "# defaults\n");
    let files = ["A.kt", "deep/src/B.kt", "nested/src/C.kt"];
    for file in files {
        p.write(file, UNFORMATTED)
    }
    assert_eq!(
        (p.run(&["."]), files.map(|file| p.read(file))),
        (run(0, "", ""), [TIGHT, TIGHT, FORMATTED].map(String::from))
    );
}
#[test]
fn excluded_files_are_skipped_even_when_a_path_names_them() {
    let p = Project::new("excluded");
    p.write(
        ".kotlinformat",
        "formatScripts = false\nexclude = vendor, **/*.input.kt\n",
    );
    for file in [
        "src/A.kt",
        "vendor/src/B.kt",
        "src/c.input.kt",
        "build.gradle.kts",
        "src/d.main.kts",
    ] {
        p.write(file, UNFORMATTED)
    }
    assert_eq!(
        p.run(&["--check", "src", "vendor/src/B.kt", "build.gradle.kts"]),
        run(
            1,
            lines(&["src/A.kt"]),
            "1 file needs formatting. To fix, run: kotlinformat src vendor/src/B.kt build.gradle.kts\n"
        )
    );
}
#[test]
fn a_config_that_cannot_be_used_stops_the_run_before_any_file_is_written() {
    let p = Project::new("unusable");
    let config = |dir: &str| p.0.join(dir).join(".kotlinformat").display().to_string();
    let mismatch = format!("requires kotlinformat 0.0.1, but this is kotlinformat {VERSION}");
    for i in 0..64 {
        p.write(&format!("a/F{i}.kt"), UNFORMATTED)
    }
    p.write("b/B.kt", UNFORMATTED);
    p.write("c/.kotlinformat", "version = 0.0.1\n");
    p.write("c/C.kt", UNFORMATTED);
    let runs = [
        ("indent = 2\nindent = none\n", &["."][..]),
        ("version = 0.0.1\n", &["a", "b"]),
        ("version = 0.0.1\n", &["c", "b"]),
    ]
    .map(|(text, args)| {
        p.write("b/.kotlinformat", text);
        p.run(args)
    });
    let written = (0..64).any(|i| p.read(&format!("a/F{i}.kt")) != UNFORMATTED);
    assert_eq!(
        (runs, written),
        (
            [
                run(
                    2,
                    "",
                    format!("{}:2: `indent` is set more than once\n", config("b"))
                ),
                run(2, "", format!("{}: {mismatch}\n", config("b"))),
                run(2, "", format!("{}: {mismatch}\n", config("b"))),
            ],
            false
        )
    );
    p.write("b/.kotlinformat", &format!("version = {VERSION}\n"));
    assert_eq!(p.run(&["b"]), run(0, "", ""));
}
#[test]
#[cfg(unix)]
fn a_config_that_cannot_be_read_is_reported_like_one_that_cannot_be_used() {
    use std::os::unix::fs::PermissionsExt;
    let p = Project::new("unreadable");
    p.write(".kotlinformat", "");
    p.write("A.kt", UNFORMATTED);
    let config = p.0.join(".kotlinformat");
    fs::set_permissions(&config, fs::Permissions::from_mode(0o000)).unwrap();
    assert_eq!(
        (p.run(&["."]), p.read("A.kt").as_str()),
        (
            run(
                2,
                "",
                format!(
                    "{}: Cannot read the config file: Permission denied (os error 13)\n",
                    config.display()
                )
            ),
            UNFORMATTED
        )
    );
}
#[test]
fn results_are_reported_once_in_path_order_whatever_order_the_files_finish_in() {
    let p = Project::new("order");
    let files: Vec<_> = (0..24).map(|i| format!("src/F{i:02}.kt")).collect();
    for (i, file) in files.iter().enumerate() {
        p.write(file, [BROKEN, UNFORMATTED, FORMATTED][i % 3])
    }
    let every_third = |start| files.iter().skip(start).step_by(3).map(|f| native(f));
    let warnings: String = every_third(0)
        .map(|f| f + ":1:8: warning: unexpected syntax\n")
        .collect();
    let unformatted: String = every_third(1).map(|f| f + "\n").collect();
    let named = native("src/F04.kt");
    assert_eq!(
        p.run(&["--check", &named, "src"]),
        run(
            1,
            unformatted,
            format!(
                "{warnings}8 files do not parse as Kotlin 2.5.0 and were left unchanged. If newer syntax is the \
                 reason, a newer kotlinformat may read it.\n8 files need formatting. To fix, run: kotlinformat {named} src\n"
            )
        )
    );
}
#[test]
fn a_file_that_fails_is_reported_and_the_other_files_are_still_formatted() {
    let p = Project::new("failing");
    p.write("src/A.kt", FAILING);
    p.write("src/B.kt", UNFORMATTED);
    fs::write(p.0.join("src/C.kt"), b"val a = \"\xff\"\n").unwrap();
    let failures = format!(
        "{}: {FAILURE}\n{}: Cannot read the file: stream did not contain valid UTF-8\n",
        native("src/A.kt"),
        native("src/C.kt")
    );
    assert_eq!(
        (
            p.run(&["--check", "src"]),
            p.run(&["src"]),
            p.read("src/A.kt"),
            p.read("src/B.kt"),
        ),
        (
            run(
                2,
                lines(&["src/B.kt"]),
                format!("{failures}1 file needs formatting. To fix, run: kotlinformat src\n")
            ),
            run(2, "", failures),
            FAILING.into(),
            FORMATTED.into(),
        )
    );
}
#[test]
fn hidden_and_build_directories_are_skipped_unless_a_path_names_them() {
    let p = Project::new("directories");
    for file in [
        "src/A.kt",
        "src/B.kts",
        "src/C.java",
        "src/d.kt/E.kt",
        "src/build/F.kt",
        "src/.hidden/G.kt",
        "src/.I.kt",
    ] {
        p.write(file, UNFORMATTED)
    }
    assert_eq!(
        p.run(&["--check", "src", &native("src/build")]).out,
        lines(&[
            "src/.I.kt",
            "src/A.kt",
            "src/B.kts",
            "src/build/F.kt",
            "src/d.kt/E.kt",
        ])
    );
}
#[test]
#[cfg(unix)]
fn linked_directories_are_searched_except_a_link_back_to_one_being_searched() {
    use std::os::unix::fs::symlink;
    let p = Project::new("links");
    p.write("root/src/A.kt", UNFORMATTED);
    symlink("src", p.0.join("root/linked")).unwrap();
    symlink(p.0.join("root"), p.0.join("root/src/loop")).unwrap();
    assert_eq!(
        p.run(&["--check", "root"]).out,
        lines(&["root/linked/A.kt", "root/src/A.kt"])
    );
}
#[test]
fn stdin_is_formatted_as_the_file_it_names() {
    let p = Project::new("stdin");
    p.write(".kotlinformat", "spaceAroundRanges = false\n");
    p.write("spaced/.kotlinformat", "# defaults\n");
    p.write(
        "sub/.kotlinformat",
        "exclude = vendor, other/*.kt\nformatScripts = false\n",
    );
    let script = "val   range = 0..9\nprintln(range)\n";
    let cases = [
        ("no name", None, UNFORMATTED, run(0, TIGHT, "")),
        (
            "file",
            Some("spaced/A.kt"),
            UNFORMATTED,
            run(0, FORMATTED, ""),
        ),
        (
            "script",
            Some("build.gradle.kts"),
            script,
            run(0, "val range = 0..9\n\nprintln(range)\n", ""),
        ),
        (
            "not a script",
            Some("A.kt"),
            script,
            run(2, "", "A.kt:2:1: unexpected syntax\n"),
        ),
        (
            "excluded",
            Some("sub/vendor/A.kt"),
            UNFORMATTED,
            run(0, UNFORMATTED, ""),
        ),
        (
            "excluded script",
            Some("sub/a.kts"),
            script,
            run(0, script, ""),
        ),
        (
            "syntax error",
            None,
            BROKEN,
            run(2, "", "<stdin>:1:8: unexpected syntax\n"),
        ),
        (
            "failure",
            Some("A.kt"),
            FAILING,
            run(2, "", format!("A.kt: {FAILURE}\n")),
        ),
    ];
    let runs = cases.each_ref().map(|(label, name, source, _)| {
        let args = match name {
            Some(name) => vec!["--stdin-name", name, "-"],
            None => vec!["-"],
        };
        (*label, p.run_with(&args, source))
    });
    assert_eq!(
        runs,
        cases
            .each_ref()
            .map(|(label, _, _, expected)| (*label, expected.clone()))
    );
}
#[test]
fn a_cached_run_reports_and_writes_what_an_uncached_run_does() {
    let p = Project::new("cached");
    let inputs = [
        (".kotlinformat", "exclude = vendor\n"),
        ("A.kt", UNFORMATTED),
        ("B.kt", FORMATTED),
        ("C.kt", BROKEN),
        ("D.kt", FAILING),
        ("vendor/E.kt", UNFORMATTED),
        ("build.gradle.kts", UNFORMATTED),
    ];
    let results = |options: &[&str]| {
        for (file, text) in inputs {
            p.write(file, text)
        }
        let check = p.run(&[options, &["--check", "."]].concat());
        let format = p.run(&[options, &["."]].concat());
        (check, format, inputs.map(|(file, _)| p.read(file)))
    };
    let uncached = results(&["--no-cache"]);
    let untouched = !p.0.join("cache").exists();
    assert_eq!(
        (untouched, results(&[]), results(&[])),
        (true, uncached.clone(), uncached)
    );
}
#[test]
fn a_run_remembers_the_formatted_files_and_does_not_format_them_again() {
    let p = Project::new("remembered");
    let key = |text: &str| Cache::key(&Config::default(), false, text.as_bytes());
    let cache = || {
        let executable = fs::read(env!("CARGO_BIN_EXE_kotlinformat")).unwrap();
        Cache::open(&p.0.join("cache"), &executable)
    };
    p.write("A.kt", FORMATTED);
    p.write("B.kt", UNFORMATTED);
    p.write("C.kt", BROKEN);
    p.write("D.kt", FAILING);
    p.run(&["--check", "."]);
    let remembered = cache();
    let known = [FORMATTED, UNFORMATTED, BROKEN, FAILING].map(|s| remembered.contains(&key(s)));
    remembered.save(&HashSet::from([key(UNFORMATTED)]));
    assert_eq!(
        (known, p.run(&["--check", "B.kt"])),
        ([true, false, false, false], run(0, "", ""))
    );
}
#[test]
fn a_cache_that_cannot_be_written_does_not_change_the_result() {
    let p = Project::new("blocked");
    p.write("cache", "");
    p.write("A.kt", FORMATTED);
    p.write("B.kt", UNFORMATTED);
    assert_eq!(
        p.run(&["--check", "."]),
        p.run(&["--no-cache", "--check", "."])
    );
}
#[test]
fn the_users_cache_directory_is_used_by_default() {
    let p = Project::new("default-cache");
    p.write("A.kt", FORMATTED);
    let home = p.0.join("home");
    let status = Command::new(env!("CARGO_BIN_EXE_kotlinformat"))
        .current_dir(&p.0)
        .envs(["HOME", "XDG_CACHE_HOME", "LOCALAPPDATA"].map(|variable| (variable, &home)))
        .arg("A.kt")
        .status()
        .unwrap();
    let cache = home
        .join(if cfg!(target_os = "macos") {
            "Library/Caches"
        } else {
            ""
        })
        .join("kotlinformat");
    assert_eq!(
        (status.code(), fs::read_dir(cache).unwrap().count()),
        (Some(0), 1)
    );
}
#[test]
fn arguments_that_cannot_be_run_print_why() {
    let p = Project::new("arguments");
    p.write("A.kt", UNFORMATTED);
    let usage = "Usage: kotlinformat [--check] <path>...";
    let version = format!("kotlinformat {VERSION}");
    let cases = [
        (&["--version"][..], 0, version.as_str(), ""),
        (&["--help"], 0, usage, ""),
        (&["--check"], 2, "", usage),
        (&["--fix", "A.kt"], 2, "", usage),
        (
            &["missing", "A.kt", "gone.kt"],
            2,
            "",
            "missing: No such file or directory",
        ),
        (&["--stdin-name", "A.kt", "A.kt"], 2, "", usage),
        (&["-", "--stdin-name"], 2, "", usage),
        (&["-", "--stdin-name", ""], 2, "", usage),
        (&["A.kt", "--cache-dir"], 2, "", usage),
    ];
    let first_line = |text: String| text.lines().next().unwrap_or("").to_string();
    assert_eq!(
        cases.map(|(args, ..)| {
            let Run { code, out, err } = p.run(args);
            (args, code, first_line(out), first_line(err))
        }),
        cases.map(|(args, code, out, err)| (args, code, out.to_string(), err.to_string()))
    );
    assert_eq!(p.read("A.kt"), UNFORMATTED);
}
