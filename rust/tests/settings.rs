use kotlinformat::{
    config::{Config, Inference},
    settings::{Lookup, Settings},
};
use std::{fs, path::Path};

#[test]
fn every_option_can_be_set() {
    let parsed = Settings::parse(
        "# Project options
version = 1.2.3

maxLineLength = 100
indent = 4
continuationIndent = 8
namedArgumentsOnSeparateLines = false
trailingCommas = true
  spaceAroundRanges=false
typeInference = EXPRESSIONS
explicitApi = false
disabledRules = sortImports, expressionBody
formatScripts = false
exclude = vendor/, **/fixtures/*.input.kt
",
    );
    let mut expected = Settings::default();
    expected.cfg = Config {
        inference: Inference::Expressions,
        explicit_api: false,
        disabled: vec!["expressionBody".into(), "sortImports".into()],
        max: 100,
        indent: 4,
        cont: 8,
        named_lines: false,
        trailing_commas: true,
        range_spaces: false,
    };
    expected.version = Some("1.2.3".into());
    expected.scripts = false;
    expected.exclude = vec!["vendor".into(), "**/fixtures/*.input.kt".into()];
    assert_eq!(parsed, Ok(expected));
}

#[test]
fn options_that_are_not_set_keep_their_defaults() {
    let mut expected = Settings::default();
    expected.cfg.trailing_commas = true;
    assert_eq!(
        Settings::parse("# nothing set\r\ntrailingCommas = true\r\n"),
        Ok(expected)
    );
}

#[test]
fn excluded_files_and_scripts_are_not_formatted() {
    let paths = [
        "Main.kt",
        "vendor/Lib.kt",
        "vendor/deep/Lib.kt",
        "app/vendor/Lib.kt",
        "vendored/Lib.kt",
        "fixtures/a.input.kt",
        "core/src/fixtures/a.input.kt",
        "core/src/fixtures/a.expected.kt",
        "core/src/fixtures/nested/a.input.kt",
        "app/Gen1.kt",
        "app/src/Gen2.kt",
        "app/src/Gen10.kt",
        "lib/Gen1.kt",
        "build.gradle.kts",
        "app/build.gradle.kts",
    ];
    let formatted = [
        "exclude = vendor, **/fixtures/*.input.kt, app/**/Gen?.kt, *.kts",
        "formatScripts = false",
        "",
    ]
    .map(|config| {
        let settings = Settings::parse(config).unwrap();
        paths
            .into_iter()
            .filter(|p| settings.includes(Path::new(p)))
            .collect::<Vec<_>>()
    });
    assert_eq!(
        formatted,
        [
            vec![
                "Main.kt",
                "app/vendor/Lib.kt",
                "vendored/Lib.kt",
                "core/src/fixtures/a.expected.kt",
                "core/src/fixtures/nested/a.input.kt",
                "app/src/Gen10.kt",
                "lib/Gen1.kt",
                "app/build.gradle.kts",
            ],
            paths[..13].to_vec(),
            paths.to_vec(),
        ]
    );
}

#[test]
fn lines_that_are_not_a_known_option_with_a_valid_value_are_rejected() {
    let cases = [
        (
            "maxLineLength = 100\nlineLength = 100",
            "2: Unknown option `lineLength`",
        ),
        ("indent", "1: Expected `option = value`, not `indent`"),
        ("indent =", "1: Expected `option = value`, not `indent =`"),
        ("= 2", "1: Expected `option = value`, not `= 2`"),
        (
            "indent = 2\n\nindent = 4",
            "3: `indent` is set more than once",
        ),
        (
            "maxLineLength = wide",
            "1: `maxLineLength` must be a positive number, not `wide`",
        ),
        (
            "indent = 0",
            "1: `indent` must be a positive number, not `0`",
        ),
        (
            "indent = 2 # default",
            "1: `indent` must be a positive number, not `2 # default`",
        ),
        (
            "trailingCommas = yes",
            "1: `trailingCommas` must be `true` or `false`, not `yes`",
        ),
        (
            "typeInference = named_calls",
            "1: `typeInference` must be one of LITERALS, NAMED_CALLS, EXPRESSIONS, not `named_calls`",
        ),
        (
            "disabledRules = sortImports, sortimports",
            "1: Unknown rule `sortimports`. The rules are redundantSemicolons, expressionBody, redundantType, \
             emptyClassBody, sortImports, clarifyingParentheses, redundantWhenBraces, loopBraces, \
             redundantTemplateBraces, modifierOrder, redundantUnit, emptyCallParentheses, \
             redundantConstructorKeyword, emptyPrimaryConstructor, redundantReturn, unusedImports, \
             negatedOperators, nullComparisonOrder, redundantElseBraces, redundantParentheses, \
             redundantAccessorType, redundantAccessor, redundantAnyBound, emptyAnnotationParentheses, \
             numberLiteralCase, redundantPublic",
        ),
        (
            "exclude = vendor, /vendor",
            "1: `exclude` takes paths relative to this file that use `/`, not `/vendor`",
        ),
        (
            "exclude = app\\vendor",
            "1: `exclude` takes paths relative to this file that use `/`, not `app\\vendor`",
        ),
    ];
    assert_eq!(
        cases.map(|(config, _)| (config, Settings::parse(config).unwrap_err())),
        cases.map(|(config, message)| (config, message.to_string()))
    );
}

#[test]
fn the_nearest_config_up_to_the_repository_root_is_found() {
    let root = std::env::temp_dir().join(format!("kf-{}-lookup", std::process::id()));
    let repository = root.join("repository");
    for dir in [
        "module/src/main/kotlin",
        "plain/src",
        "ignored/.kotlinformat",
        ".git",
    ] {
        fs::create_dir_all(repository.join(dir)).unwrap();
    }
    fs::write(root.join(".kotlinformat"), "indent = 3\n").unwrap();
    fs::write(repository.join("module/.kotlinformat"), "indent = 4\n").unwrap();
    let mut lookup = Lookup::default();
    let indents = [
        repository.join("module"),
        repository.join("module/src/main/kotlin"),
        repository.join("plain/src"),
        repository.join("ignored"),
        root.clone(),
        repository.join("module/src/main/kotlin"),
    ]
    .map(|dir| lookup.find(&dir).unwrap().cfg.indent);
    fs::remove_dir_all(&root).unwrap();
    assert_eq!(indents, [4, 4, 2, 2, 3, 4]);
}
