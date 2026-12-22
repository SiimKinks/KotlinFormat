#[allow(non_camel_case_types)]
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum K {
    STRING_PREFIX,
    ABSTRACT_KEYWORD,
    ACTUAL_KEYWORD,
    ALL_KEYWORD,
    AND,
    ANDAND,
    ANNOTATED_EXPRESSION,
    ANNOTATION,
    ANNOTATION_ENTRY,
    ANNOTATION_KEYWORD,
    ANNOTATION_TARGET,
    ARRAY_ACCESS_EXPRESSION,
    ARROW,
    AS_KEYWORD,
    AS_SAFE,
    AT,
    BACKING_FIELD,
    BINARY_EXPRESSION,
    BINARY_WITH_TYPE,
    BLOCK,
    BLOCK_COMMENT,
    BODY,
    BOOLEAN_CONSTANT,
    BREAK,
    BREAK_KEYWORD,
    BY_KEYWORD,
    CALLABLE_REFERENCE_EXPRESSION,
    CALL_EXPRESSION,
    CATCH,
    CATCH_KEYWORD,
    CHARACTER_CONSTANT,
    CHARACTER_LITERAL,
    CLASS,
    CLASS_BODY,
    CLASS_INITIALIZER,
    CLASS_KEYWORD,
    CLASS_LITERAL_EXPRESSION,
    CLOSING_QUOTE,
    COLLECTION_LITERAL_EXPRESSION,
    COLON,
    COLONCOLON,
    COMMA,
    COMPANION_BLOCK,
    COMPANION_KEYWORD,
    CONDITION,
    CONSTRUCTOR_CALLEE,
    CONSTRUCTOR_DELEGATION_CALL,
    CONSTRUCTOR_DELEGATION_REFERENCE,
    CONSTRUCTOR_KEYWORD,
    CONST_KEYWORD,
    CONTEXT_KEYWORD,
    CONTEXT_PARAMETER_LIST,
    CONTEXT_RECEIVER,
    CONTINUE,
    CONTINUE_KEYWORD,
    CONTRACT_EFFECT_LIST,
    CONTRACT_KEYWORD,
    CROSSINLINE_KEYWORD,
    DATA_KEYWORD,
    DELEGATED_SUPER_TYPE_ENTRY,
    DELEGATE_KEYWORD,
    DESTRUCTURING_DECLARATION,
    DESTRUCTURING_DECLARATION_ENTRY,
    DIV,
    DIVEQ,
    DOC_COMMENT,
    DOT,
    DOT_QUALIFIED_EXPRESSION,
    DOUBLE_ARROW,
    DO_KEYWORD,
    DO_WHILE,
    DYNAMIC_KEYWORD,
    DYNAMIC_TYPE,
    ELSE,
    ELSE_KEYWORD,
    ELVIS,
    ENUM_ENTRY,
    ENUM_ENTRY_SUPERCLASS_REFERENCE_EXPRESSION,
    ENUM_KEYWORD,
    EOF,
    EOL_COMMENT,
    EQ,
    EQEQ,
    EQEQEQ,
    ERROR_KEYWORD,
    ERROR_SAFE_ACCESS,
    ESCAPE_SEQUENCE,
    ESCAPE_STRING_TEMPLATE_ENTRY,
    EXCL,
    EXCLEQ,
    EXCLEQEQEQ,
    EXCLEXCL,
    EXPECT_KEYWORD,
    EXTERNAL_KEYWORD,
    FALSE_KEYWORD,
    FIELD_KEYWORD,
    FILE,
    FILE_ANNOTATION_LIST,
    FILE_KEYWORD,
    FINALLY,
    FINALLY_KEYWORD,
    FINAL_KEYWORD,
    FLOAT_CONSTANT,
    FLOAT_LITERAL,
    FOR,
    FOR_KEYWORD,
    FUN,
    FUNCTION_LITERAL,
    FUNCTION_TYPE,
    FUNCTION_TYPE_RECEIVER,
    FUN_KEYWORD,
    GET_KEYWORD,
    GT,
    GTEQ,
    IDENTIFIER,
    IF,
    IF_KEYWORD,
    IMPORT_ALIAS,
    IMPORT_DIRECTIVE,
    IMPORT_KEYWORD,
    IMPORT_LIST,
    INDICES,
    INFIX_KEYWORD,
    INITIALIZER_LIST,
    INIT_KEYWORD,
    INLINE_KEYWORD,
    INNER_KEYWORD,
    INTEGER_CONSTANT,
    INTEGER_LITERAL,
    INTERFACE_KEYWORD,
    INTERNAL_KEYWORD,
    INTERSECTION_TYPE,
    IN_KEYWORD,
    IS_EXPRESSION,
    IS_KEYWORD,
    KDOC_END,
    LABEL,
    LABELED_EXPRESSION,
    LABEL_QUALIFIER,
    LAMBDA_ARGUMENT,
    LAMBDA_EXPRESSION,
    LATEINIT_KEYWORD,
    LBRACE,
    LBRACKET,
    LITERAL_STRING_TEMPLATE_ENTRY,
    LONG_STRING_TEMPLATE_ENTRY,
    LONG_TEMPLATE_ENTRY_END,
    LONG_TEMPLATE_ENTRY_START,
    LOOP_RANGE,
    LPAR,
    LT,
    LTEQ,
    MINUS,
    MINUSEQ,
    MINUSMINUS,
    MODIFIER_LIST,
    MUL,
    MULTEQ,
    NOINLINE_KEYWORD,
    NOT_IN,
    NOT_IS,
    NULL,
    NULLABLE_TYPE,
    NULL_KEYWORD,
    OBJECT_DECLARATION,
    OBJECT_KEYWORD,
    OBJECT_LITERAL,
    OPEN_KEYWORD,
    OPEN_QUOTE,
    OPERATION_REFERENCE,
    OPERATOR_KEYWORD,
    OR,
    OROR,
    OUT_KEYWORD,
    OVERRIDE_KEYWORD,
    PACKAGE_DIRECTIVE,
    PACKAGE_KEYWORD,
    PARAM_KEYWORD,
    PARENTHESIZED,
    PERC,
    PERCEQ,
    PLUS,
    PLUSEQ,
    PLUSPLUS,
    POSTFIX_EXPRESSION,
    PREFIX_EXPRESSION,
    PRIMARY_CONSTRUCTOR,
    PRIVATE_KEYWORD,
    PROPERTY,
    PROPERTY_ACCESSOR,
    PROPERTY_DELEGATE,
    PROPERTY_KEYWORD,
    PROTECTED_KEYWORD,
    PUBLIC_KEYWORD,
    QUEST,
    RANGE,
    RANGE_UNTIL,
    RBRACE,
    RBRACKET,
    RECEIVER_KEYWORD,
    REFERENCE_EXPRESSION,
    REGULAR_STRING_PART,
    REIFIED_KEYWORD,
    RETURN,
    RETURN_KEYWORD,
    RPAR,
    SAFE_ACCESS,
    SAFE_ACCESS_EXPRESSION,
    SCRIPT,
    SCRIPT_INITIALIZER,
    SEALED_KEYWORD,
    SECONDARY_CONSTRUCTOR,
    SEMICOLON,
    SETPARAM_KEYWORD,
    SET_KEYWORD,
    SHEBANG_COMMENT,
    SHORT_STRING_TEMPLATE_ENTRY,
    SHORT_TEMPLATE_ENTRY_START,
    STRING_TEMPLATE,
    SUPER_EXPRESSION,
    SUPER_KEYWORD,
    SUPER_TYPE_CALL_ENTRY,
    SUPER_TYPE_ENTRY,
    SUPER_TYPE_LIST,
    SUSPEND_KEYWORD,
    TAILREC_KEYWORD,
    THEN,
    THIS_EXPRESSION,
    THIS_KEYWORD,
    THROW,
    THROW_KEYWORD,
    TRUE_KEYWORD,
    TRY,
    TRY_KEYWORD,
    TYPEALIAS,
    TYPEOF_KEYWORD,
    TYPE_ALIAS_KEYWORD,
    TYPE_ARGUMENT_LIST,
    TYPE_CONSTRAINT,
    TYPE_CONSTRAINT_LIST,
    TYPE_PARAMETER,
    TYPE_PARAMETER_LIST,
    TYPE_PROJECTION,
    TYPE_REFERENCE,
    UNION_TYPE,
    USER_TYPE,
    VALUE_ARGUMENT,
    VALUE_ARGUMENT_LIST,
    VALUE_ARGUMENT_NAME,
    VALUE_KEYWORD,
    VALUE_PARAMETER,
    VALUE_PARAMETER_LIST,
    VAL_KEYWORD,
    VARARG_KEYWORD,
    VAR_KEYWORD,
    WHEN,
    WHEN_CONDITION_EXPRESSION,
    WHEN_CONDITION_IN_RANGE,
    WHEN_CONDITION_IS_PATTERN,
    WHEN_ENTRY,
    WHEN_ENTRY_GUARD,
    WHEN_KEYWORD,
    WHERE_KEYWORD,
    WHILE,
    WHILE_KEYWORD,
    WHITE_SPACE,
}
#[derive(Clone, Copy)]
pub struct Span(pub u32, pub u32);
impl Span {
    pub fn start(self) -> u32 {
        self.0
    }
    pub fn end(self) -> u32 {
        self.1
    }
    pub fn is_empty(self) -> bool {
        self.0 == self.1
    }
}
struct Node {
    k: K,
    span: Span,
    parent: u32,
    end: u32,
    prev: u32,
    last: u32,
    leaf: bool,
    next_kind: u32,
}
const KIND_COUNT: usize = K::WHITE_SPACE as usize + 1;
pub struct Tree {
    first: [u32; KIND_COUNT],
    src: String,
    nodes: Vec<Node>,
}
const NONE: u32 = u32::MAX;
impl Tree {
    pub(crate) fn new(src: &str) -> Self {
        Self {
            src: src.into(),
            nodes: vec![],
            first: [NONE; KIND_COUNT],
        }
    }
    pub(crate) fn push(&mut self, k: K, span: Span, parent: Option<u32>, leaf: bool) -> u32 {
        let i = self.nodes.len() as u32;
        let prev = parent.map_or(NONE, |p| {
            std::mem::replace(&mut self.nodes[p as usize].last, i)
        });
        self.nodes.push(Node {
            k,
            span,
            parent: parent.unwrap_or(NONE),
            end: i + 1,
            prev,
            last: NONE,
            leaf,
            next_kind: NONE,
        });
        i
    }
    pub(crate) fn finish(&mut self, i: u32) {
        if i == 0 {
            for (index, node) in self.nodes.iter_mut().enumerate().rev() {
                node.next_kind = std::mem::replace(&mut self.first[node.k as usize], index as u32)
            }
        }

        self.nodes[i as usize].end = self.nodes.len() as u32
    }
    fn node(&self, i: u32) -> &Node {
        &self.nodes[i as usize]
    }
    pub(crate) fn len(&self) -> usize {
        self.nodes.len()
    }
    pub fn text(&self) -> &str {
        &self.src
    }
    pub fn text_range(&self, i: u32) -> Span {
        self.node(i).span
    }
    pub fn kind(&self, i: u32) -> K {
        self.node(i).k
    }
    pub fn is_token(&self, i: u32) -> bool {
        self.node(i).leaf
    }
    pub fn subtree_end(&self, i: u32) -> u32 {
        self.node(i).end
    }
    pub fn first_child(&self, i: u32) -> Option<u32> {
        (i + 1 < self.subtree_end(i)).then_some(i + 1)
    }
    pub fn last_child(&self, i: u32) -> Option<u32> {
        Some(self.node(i).last).filter(|&p| p != NONE)
    }
    pub fn parent(&self, i: u32) -> Option<u32> {
        Some(self.node(i).parent).filter(|&p| p != NONE)
    }
    pub fn prev_sibling(&self, i: u32) -> Option<u32> {
        Some(self.node(i).prev).filter(|&p| p != NONE)
    }
    pub fn next_sibling(&self, i: u32) -> Option<u32> {
        let j = self.subtree_end(i);
        (j < self.subtree_end(self.parent(i)?)).then_some(j)
    }
    pub fn find_kinds<const A: usize, const B: usize>(
        &self,
        i: u32,
        branches: [K; A],
        tokens: [K; B],
    ) -> impl Iterator<Item = u32> + '_ {
        let mut branch_heads = branches.map(|k| self.first[k as usize]);
        let mut token_heads = tokens.map(|k| self.first[k as usize]);
        let mut subtree = i..self.subtree_end(i);
        std::iter::from_fn(move || {
            if i != 0 {
                return subtree.find(|&x| {
                    let n = self.node(x);
                    if n.leaf {
                        tokens.contains(&n.k)
                    } else {
                        branches.contains(&n.k)
                    }
                });
            }
            loop {
                let head = branch_heads
                    .iter_mut()
                    .chain(token_heads.iter_mut())
                    .min_by_key(|v| **v)?;
                if *head == NONE {
                    return None;
                }
                let index = *head;
                let n = self.node(index);
                *head = n.next_kind;
                if if n.leaf {
                    tokens.contains(&n.k)
                } else {
                    branches.contains(&n.k)
                } {
                    return Some(index);
                }
            }
        })
    }
}
