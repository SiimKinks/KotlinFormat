use kotlinformat::{
    config::Config,
    failure::Failure,
    format::{Formatted, format, format_with_diagnostics, parse},
    settings::Settings,
    tree::{K, Syntax},
};
use std::{fs, path::Path};
struct Random(u64);
impl Random {
    fn below(&mut self, end: u64) -> usize {
        self.0 ^= self.0 << 13;
        self.0 ^= self.0 >> 7;
        self.0 ^= self.0 << 17;
        (self.0 % end) as usize
    }
    fn whitespace(&mut self, original: &str) -> String {
        let breaks = match original.matches('\n').count() {
            0 => return " ".repeat(1 + self.below(3)),
            1 => 1,
            _ => 2 + self.below(2),
        };
        let (before, after) = (self.below(3), self.below(9));
        format!("{:before$}{}{:after$}", "", "\n".repeat(breaks), "")
    }
}
fn perturb(source: &str, script: bool, layout: &Formatted, random: &mut Random) -> String {
    let tree = parse(source, script).unwrap();
    let t = Syntax::new(&tree, script);
    let fallbacks = layout.fallbacks.iter().map(|(range, _)| range);
    let kept: Vec<_> = fallbacks.chain(&layout.anchored).collect();
    t.all(0)
        .filter(|&n| tree.is_token(n))
        .map(|n| {
            let (start, end) = (t.start(n), t.end(n));
            let keeps = kept.iter().any(|k| start < k.end && end > k.start);
            if t.kind(n) == K::WHITE_SPACE && !keeps {
                random.whitespace(t.text(n))
            } else {
                t.text(n).to_string()
            }
        })
        .collect()
}
#[test]
fn whitespace_in_the_input_does_not_change_the_output() {
    let mut bump = bumpalo::Bump::new();
    let mut failures = vec![];
    for (name, script, cfg, _, expected) in fixtures() {
        let layout = format_with_diagnostics(&expected, script, &cfg, &mut bump).unwrap();
        if layout.rewritten.text() != expected {
            failures.push(format!("{name}: rewrite rules change the expected file"));
            continue;
        }
        let seed = name
            .bytes()
            .fold(1, |seed, b| seed * 31 % 1_000_003 + u64::from(b));
        let mut random = Random(seed);
        for attempt in 0..10 {
            let source = perturb(&expected, script, &layout, &mut random);
            match format(&source, script, &cfg, &mut bump) {
                Ok(output) if output == expected => (),
                result => {
                    failures.push(format!("{name} #{attempt}: {result:?} from:\n{source}"));
                    break;
                }
            }
        }
    }
    assert!(
        failures.is_empty(),
        "{} failures\n{}",
        failures.len(),
        failures.join("\n")
    );
}
#[test]
fn comments_anywhere_keep_the_output_stable() {
    let comments = [
        "/* c */",
        " /** c */ ",
        " // c\n",
        "\n// c\n",
        "\n/* c */\n",
    ];
    let mut bump = bumpalo::Bump::new();
    let mut failures = vec![];
    for (name, script, cfg, input, _) in fixtures() {
        let tree = parse(&input, script).unwrap();
        let t = Syntax::new(&tree, script);
        let tokens: Vec<_> = t.all(0).filter(|&n| tree.is_token(n)).collect();
        let mut random = Random(1 + tokens.len() as u64);
        for _ in 0..10 {
            let source: String = tokens
                .iter()
                .map(|&n| match random.below(100) {
                    0 => format!("{}{}", comments[random.below(5)], t.text(n)),
                    _ => t.text(n).to_string(),
                })
                .collect();
            let output = format(&source, script, &cfg, &mut bump);
            if matches!(output, Err(Failure::Syntax(_))) {
                continue;
            }
            let again = output
                .as_ref()
                .map(|output| format(output, script, &cfg, &mut bump));
            if !matches!((&output, &again), (Ok(a), Ok(Ok(b))) if a == b) {
                failures.push(format!("{name}: {output:?} from:\n{source}"));
                break;
            }
        }
    }
    assert!(
        failures.is_empty(),
        "{} failures\n{}",
        failures.len(),
        failures.join("\n")
    );
}
fn fixtures() -> Vec<(String, bool, Config, String, String)> {
    let root = Path::new("tests/fixtures");
    let mut fixtures = vec![];
    for entry in fs::read_dir(root).unwrap() {
        let file = entry.unwrap().file_name().into_string().unwrap();
        let Some((name, ext)) = file.split_once(".input.") else {
            continue;
        };
        let read = |file: String| fs::read_to_string(root.join(file)).unwrap();
        let config = root.join(format!("{name}.kotlinformat"));
        let cfg = if config.exists() {
            Settings::read(&config).unwrap().cfg
        } else {
            Config::default()
        };
        fixtures.push((
            name.to_string(),
            ext == "kts",
            cfg,
            read(file.clone()),
            read(format!("{name}.expected.{ext}")),
        ))
    }
    assert!(!fixtures.is_empty());
    fixtures.sort_by(|a, b| a.0.cmp(&b.0));
    fixtures
}
#[test]
fn repository_fixtures() {
    let mut failures = vec![];
    let mut bump = bumpalo::Bump::new();
    let fixtures = fixtures();
    for (name, script, cfg, input, expected) in &fixtures {
        for (label, src) in [("input", input), ("idempotence", expected)] {
            match format(src, *script, cfg, &mut bump) {
                Err(e) => failures.push(format!("{name} {label}: {e}")),
                Ok(got) if got != *expected => {
                    let i = got
                        .lines()
                        .zip(expected.lines())
                        .take_while(|(a, b)| a == b)
                        .count();
                    failures.push(format!(
                        "{name} {label} line {}: {:?} expected {:?}",
                        i + 1,
                        got.lines().nth(i),
                        expected.lines().nth(i)
                    ))
                }
                _ => (),
            }
        }
    }
    assert!(
        failures.is_empty(),
        "{} failures across {} fixtures\n{}",
        failures.len(),
        fixtures.len(),
        failures.join("\n")
    );
}
