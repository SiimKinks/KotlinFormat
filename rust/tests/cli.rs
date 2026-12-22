use std::{
    fs,
    io::Write,
    path::PathBuf,
    process::{Command, Stdio},
};
struct Project(PathBuf);
impl Project {
    fn new(name: &str) -> Self {
        let dir = std::env::temp_dir().join(format!("kf-{}-{name}", std::process::id()));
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
        fs::write(self.0.join(file), s).unwrap()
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
fn stdin_distinguishes_errors_and_exclusions() {
    let p = Project::new("stdin");
    p.write(
        ".kotlinformat",
        "exclude = **/fixtures, other/*.kt\nformatScripts = false\n",
    );
    for (name, source, code, want) in [
        ("a.kt", "fun (", 2, ""),
        ("a.kts", "println( 4 )", 0, "println( 4 )"),
        ("dir/fixtures/c.kt", "val x=1", 0, "val x=1"),
        ("a.kt", "val x=1", 0, "val x = 1\n"),
    ] {
        let mut child = p
            .cli()
            .args(["--stdin-name", name, "-"])
            .stdin(Stdio::piped())
            .stdout(Stdio::piped())
            .stderr(Stdio::piped())
            .spawn()
            .unwrap();
        child
            .stdin
            .take()
            .unwrap()
            .write_all(source.as_bytes())
            .unwrap();
        let out = child.wait_with_output().unwrap();
        assert_eq!(
            (out.status.code(), out.stdout.as_slice()),
            (Some(code), want.as_bytes()),
            "{name}"
        )
    }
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
