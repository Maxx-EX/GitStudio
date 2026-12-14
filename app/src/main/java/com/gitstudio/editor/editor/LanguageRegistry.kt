package com.gitstudio.editor.editor

/**
 * 语言注册表：编辑器的语法高亮完全由这张表驱动。
 * 想加一门新语言，只需要在 [all] 里追加一条描述，不用改高亮引擎。
 */
data class LanguageSpec(
    val id: String,
    val displayName: String,
    val extensions: List<String>,
    val keywords: Set<String> = emptySet(),
    val types: Set<String> = emptySet(),
    val lineComments: List<String> = listOf("//"),
    val blockCommentStart: String? = "/*",
    val blockCommentEnd: String? = "*/",
    val stringDelimiters: List<Char> = listOf('"', '\''),
    val annotationPrefix: Char? = '@',
    val caseInsensitive: Boolean = false,
    val markup: Boolean = false,
    val css: Boolean = false,
    val preprocessor: Boolean = false,
    val lineOriented: Boolean = false   // 注释占整行（如 Python/Shell 的 #）
)

private fun kws(src: String): Set<String> =
    src.split(' ', '\n').filter { it.isNotBlank() }.toSet()

object LanguageRegistry {

    private val kotlin = LanguageSpec(
        id = "kotlin", displayName = "Kotlin", extensions = listOf("kt", "kts"),
        keywords = kws(
            """package import class interface object fun val var if else when for while do return
            break continue try catch finally throw is as in out by where typealias init constructor
            super this null true false override open private public protected internal abstract
            sealed data enum companion const lateinit suspend inline operator infix vararg reified
            crossinline noinline external actual expect annotation tailrec value get set field it
            companion object typealias"""),
        types = kws(
            """Int Long Short Byte Float Double Boolean Char String Unit Any Nothing List Map Set
            Array MutableList MutableMap MutableSet Pair Triple Flow StateFlow SharedFlow Channel
            Deferred CompletableDeferred Result Sequence Function Comparator Regex""")
    )

    private val java = LanguageSpec(
        id = "java", displayName = "Java", extensions = listOf("java"),
        keywords = kws(
            """abstract assert boolean break byte case catch char class const continue default do
            double else enum extends final finally float for goto if implements import instanceof
            int interface long native new package private protected public return short static
            strictfp super switch synchronized this throw throws transient try void volatile while
            var record sealed permits yield"""),
        types = kws(
            """String Object Integer Long Double Float Boolean Character Byte Short List Map Set
            ArrayList HashMap HashSet Optional Stream Collectors Thread Runnable Exception
            RuntimeException Override Deprecated SuppressWarnings FunctionalInterface""")
    )

    private val c = LanguageSpec(
        id = "c", displayName = "C", extensions = listOf("c", "h"),
        keywords = kws(
            """auto break case char const continue default do double else enum extern float for goto
            if inline int long register restrict return short signed sizeof static struct switch
            typedef union unsigned void volatile while _Bool _Complex _Atomic _Static_assert
            _Alignas _Alignof _Generic _Noreturn"""),
        types = kws(
            """size_t ssize_t uint8_t uint16_t uint32_t uint64_t int8_t int16_t int32_t int64_t
            FILE DIR sockaddr pthread_t bool ptrdiff_t va_list wchar_t"""),
        preprocessor = true
    )

    private val cpp = LanguageSpec(
        id = "cpp", displayName = "C++", extensions = listOf("cpp", "cc", "cxx", "hpp", "hh", "hxx", "ino"),
        keywords = kws(
            """alignas alignof and and_eq asm auto bitand bitor bool break case catch char char8_t
            char16_t char32_t class compl concept const consteval constexpr constinit const_cast
            continue co_await co_return co_yield decltype default delete do double dynamic_cast
            else enum explicit export extern false float for friend goto if inline int long mutable
            namespace new noexcept not not_eq nullptr operator or or_eq private protected public
            register reinterpret_cast requires return short signed sizeof static static_assert
            static_cast struct switch template this thread_local throw true try typedef typeid
            typename union unsigned using virtual void volatile wchar_t while xor xor_eq override
            final"""),
        types = kws(
            """std string vector map set unordered_map unordered_set shared_ptr unique_ptr weak_ptr
            optional variant tuple array deque list queue stack size_t int8_t int16_t int32_t int64_t
            uint8_t uint16_t uint32_t uint64_t"""),
        preprocessor = true
    )

    private val csharp = LanguageSpec(
        id = "csharp", displayName = "C#", extensions = listOf("cs"),
        keywords = kws(
            """abstract as base bool break byte case catch char checked class const continue decimal
            default delegate do double else enum event explicit extern false finally fixed float for
            foreach goto if implicit in int interface internal is lock long namespace new null object
            operator out override params private protected public readonly ref return sbyte sealed
            short sizeof stackalloc static string struct switch this throw true try typeof uint ulong
            unchecked unsafe ushort using virtual void volatile while var async await yield record
            init required"""),
        types = kws(
            """String Int32 Int64 Boolean Double List Dictionary IEnumerable IList Task Console
            Exception Nullable DateTime Guid""")
    )

    private val swift = LanguageSpec(
        id = "swift", displayName = "Swift", extensions = listOf("swift"),
        keywords = kws(
            """associatedtype class deinit enum extension fileprivate func import init inout internal
            let open operator private protocol public rethrows static struct subscript typealias var
            break case continue default defer do else fallthrough for guard if in repeat return
            switch where while as Any catch false is nil super self Self throw throws true try
            async await actor some any"""),
        types = kws("""Int Double Float String Bool Array Dictionary Set Optional Result AnyObject
            UIView UIViewController""")
    )

    private val objc = LanguageSpec(
        id = "objc", displayName = "Objective-C", extensions = listOf("mm"),
        keywords = kws("""@interface @implementation @end @property @synthesize @dynamic @protocol
            @class @selector @encode @synchronized @autoreleasepool @try @catch @finally @throw
            @import @compatibility_alias self super nil YES NO id instancetype"""),
        types = kws("""NSString NSArray NSDictionary NSNumber NSObject NSInteger CGFloat CGRect"""),
        preprocessor = true
    )

    private val go = LanguageSpec(
        id = "go", displayName = "Go", extensions = listOf("go"),
        keywords = kws(
            """break case chan const continue default defer else fallthrough for func go goto if
            import interface map package range return select struct switch type var"""),
        types = kws("""string int int8 int16 int32 int64 uint uint8 uint16 uint32 uint64 uintptr
            byte rune float32 float64 complex64 complex128 bool error any""")
    )

    private val rust = LanguageSpec(
        id = "rust", displayName = "Rust", extensions = listOf("rs"),
        keywords = kws(
            """as async await break const continue crate dyn else enum extern false fn for if impl
            in let loop match mod move mut pub ref return self Self static struct super trait true
            type unsafe use where while yield macro_rules"""),
        types = kws("""i8 i16 i32 i64 i128 isize u8 u16 u32 u64 u128 usize f32 f64 bool char str
            String Vec Option Result Box Rc Arc HashMap HashSet""")
    )

    private val python = LanguageSpec(
        id = "python", displayName = "Python", extensions = listOf("py", "pyw", "pyi"),
        keywords = kws(
            """and as assert async await break class continue def del elif else except False finally
            for from global if import in is lambda None nonlocal not or pass raise return True try
            while with yield match case type"""),
        types = kws("""int str float bool bytes list dict set tuple object Exception BaseException
            Optional List Dict Set Tuple Any Callable Iterable Iterator"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        stringDelimiters = listOf('"', '\''), annotationPrefix = '@', lineOriented = true
    )

    private val js = LanguageSpec(
        id = "javascript", displayName = "JavaScript", extensions = listOf("js", "mjs", "cjs", "jsx"),
        keywords = kws(
            """async await break case catch class const continue debugger default delete do else
            export extends finally for from function get if import in instanceof let new of return
            set static super switch this throw try typeof var void while with yield"""),
        types = kws("""Array Object String Number Boolean Symbol BigInt Promise Map Set WeakMap
            WeakSet JSON Math Date RegExp Error Function""")
    )

    private val ts = LanguageSpec(
        id = "typescript", displayName = "TypeScript", extensions = listOf("ts", "tsx", "mts"),
        keywords = kws(
            """abstract any as assert async await break case catch class const constructor continue
            declare default delete do else enum export extends finally for from function get if
            implements import in infer instanceof interface is keyof let module namespace never new
            of out override private protected public readonly return satisfies set static super
            switch symbol this throw try type typeof undefined unique unknown var void while yield"""),
        types = kws("""string number boolean object symbol bigint unknown never any void Array
            Record Partial Readonly Promise Map Set Date RegExp Error""")
    )

    private val dart = LanguageSpec(
        id = "dart", displayName = "Dart", extensions = listOf("dart"),
        keywords = kws(
            """abstract as assert async await break case catch class const continue covariant default
            deferred do dynamic else enum export extends extension external factory false final
            finally for Function get hide if implements import in interface is late library mixin
            new null on operator part required rethrow return set show static super switch sync
            this throw true try typedef var void while with yield"""),
        types = kws("""int double num String bool List Map Set Future Stream Widget BuildContext""")
    )

    private val php = LanguageSpec(
        id = "php", displayName = "PHP", extensions = listOf("php", "phtml"),
        keywords = kws(
            """abstract and array as break callable case catch class clone const continue declare
            default do echo else elseif empty enddeclare endfor endforeach endif endswitch endwhile
            enum eval exit extends final finally fn for foreach function global goto if implements
            include include_once instanceof insteadof interface isset list match namespace new or
            print private protected public readonly require require_once return static switch throw
            trait try unset use var while xor yield"""),
        types = kws("""int float string bool array object mixed void never iterable self parent"""),
        annotationPrefix = '#'
    )

    private val ruby = LanguageSpec(
        id = "ruby", displayName = "Ruby", extensions = listOf("rb", "rake", "gemspec"),
        keywords = kws(
            """BEGIN END alias and begin break case class def defined? do else elsif end ensure false
            for if in module next nil not or redo rescue retry return self super then true undef
            unless until when while yield require attr_accessor attr_reader attr_writer private
            protected public include extend"""),
        types = kws("""String Integer Float Array Hash Symbol Range Proc Lambda Struct Module Class"""),
        lineComments = listOf("#"), blockCommentStart = "=begin", blockCommentEnd = "=end",
        annotationPrefix = null, lineOriented = true
    )

    private val perl = LanguageSpec(
        id = "perl", displayName = "Perl", extensions = listOf("pl", "pm"),
        keywords = kws(
            """my our local sub use no package require if elsif else unless while for foreach do last
            next redo return print say die warn eval qw q qq m s tr y and or not xor eq ne lt gt le
            ge cmp"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val lua = LanguageSpec(
        id = "lua", displayName = "Lua", extensions = listOf("lua"),
        keywords = kws(
            """and break do else elseif end false for function goto if in local nil not or repeat
            return then true until while self"""),
        types = kws("""string number boolean table function thread userdata"""),
        lineComments = listOf("--"), blockCommentStart = "--[[", blockCommentEnd = "]]",
        annotationPrefix = null
    )

    private val shell = LanguageSpec(
        id = "shell", displayName = "Shell", extensions = listOf("sh", "bash", "zsh", "fish", "ksh"),
        keywords = kws(
            """if then else elif fi for while until do done case esac function in select time coproc
            return exit break continue local export readonly declare typeset unset shift source alias
            unalias eval exec trap set test"""),
        types = kws("""echo printf read cd pwd ls cat grep sed awk find xargs curl wget git make"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val powershell = LanguageSpec(
        id = "powershell", displayName = "PowerShell", extensions = listOf("ps1", "psm1"),
        keywords = kws(
            """begin break catch class continue data define do dynamicparam else elseif end enum exit
            filter finally for foreach from function hidden if in param process return static switch
            throw trap try until using var while workflow"""),
        lineComments = listOf("#"), blockCommentStart = "<#", blockCommentEnd = "#>",
        annotationPrefix = null, lineOriented = true, caseInsensitive = true
    )

    private val sql = LanguageSpec(
        id = "sql", displayName = "SQL", extensions = listOf("sql", "mysql", "pgsql"),
        keywords = kws(
            """add all alter and any as asc backup between by case check column constraint create
            database default delete desc distinct drop exec exists foreign from full group having in
            index inner insert into is join key left like limit not null offset on or order outer
            primary procedure right rownum select set table top truncate union unique update values
            view where with"""),
        types = kws("""int bigint smallint tinyint varchar nvarchar char text date datetime timestamp
            decimal numeric float double boolean blob clob json uuid"""),
        lineComments = listOf("--"), blockCommentStart = "/*", blockCommentEnd = "*/",
        annotationPrefix = null, caseInsensitive = true
    )

    private val html = LanguageSpec(
        id = "html", displayName = "HTML", extensions = listOf("html", "htm", "xhtml", "vue", "svelte"),
        keywords = kws(
            """html head body div span p a img ul ol li table thead tbody tr td th form input button
            select option textarea label script style link meta title h1 h2 h3 h4 h5 h6 header footer
            nav section article aside main canvas svg video audio source iframe template slot"""),
        lineComments = listOf(), blockCommentStart = "<!--", blockCommentEnd = "-->",
        stringDelimiters = listOf('"', '\''), annotationPrefix = null, markup = true
    )

    private val xml = LanguageSpec(
        id = "xml", displayName = "XML", extensions = listOf("xml", "xsd", "xsl", "plist", "svg", "layout"),
        lineComments = listOf(), blockCommentStart = "<!--", blockCommentEnd = "-->",
        stringDelimiters = listOf('"', '\''), annotationPrefix = null, markup = true
    )

    private val css = LanguageSpec(
        id = "css", displayName = "CSS", extensions = listOf("css", "scss", "sass", "less"),
        keywords = kws(
            """important media import keyframes font-face supports page charset namespace
            display position top right bottom left float clear overflow visibility z-index width
            height margin padding border background color font text-align flex grid gap transform
            transition animation opacity box-shadow border-radius align-items justify-content"""),
        lineComments = listOf(), blockCommentStart = "/*", blockCommentEnd = "*/",
        annotationPrefix = null, css = true
    )

    private val json = LanguageSpec(
        id = "json", displayName = "JSON", extensions = listOf("json", "jsonc", "geojson"),
        keywords = kws("true false null"),
        lineComments = listOf("//"), blockCommentStart = "/*", blockCommentEnd = "*/",
        annotationPrefix = null
    )

    private val yaml = LanguageSpec(
        id = "yaml", displayName = "YAML", extensions = listOf("yml", "yaml"),
        keywords = kws("true false null yes no on off"),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val toml = LanguageSpec(
        id = "toml", displayName = "TOML", extensions = listOf("toml", "ini", "cfg", "conf", "properties"),
        keywords = kws("true false"),
        lineComments = listOf("#", ";"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val markdown = LanguageSpec(
        id = "markdown", displayName = "Markdown", extensions = listOf("md", "markdown", "mdx", "rst"),
        keywords = emptySet(),
        lineComments = listOf(), blockCommentStart = "<!--", blockCommentEnd = "-->",
        annotationPrefix = null
    )

    private val gradle = LanguageSpec(
        id = "gradle", displayName = "Gradle", extensions = listOf("gradle"),
        keywords = kws(
            """plugins apply plugin id version implementation api compileOnly runtimeOnly testImplementation
            android dependencies repositories mavenCentral google buildscript classpath task def ext
            namespace compileSdk minSdk targetSdk defaultConfig buildTypes release debug signingConfigs
            sourceSets kotlinOptions compileOptions externalNativeBuild cmake ndk abiFilters"""),
        types = kws("""String Int Boolean File Project Configuration""")
    )

    private val groovy = LanguageSpec(
        id = "groovy", displayName = "Groovy", extensions = listOf("groovy", "gvy"),
        keywords = kws(
            """abstract as assert break case catch class const continue def default do else enum
            extends final finally for goto if implements import in instanceof interface native new
            package private protected public return static strictfp super switch synchronized this
            throw throws transient try volatile while trait"""),
        types = kws("""String Integer Boolean List Map Closure""")
    )

    private val makefile = LanguageSpec(
        id = "makefile", displayName = "Makefile", extensions = listOf("mk", "mak"),
        keywords = kws("""include define endef ifeq ifneq ifdef ifndef else endif export unexport
            override phony"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val cmake = LanguageSpec(
        id = "cmake", displayName = "CMake", extensions = listOf("cmake"),
        keywords = kws(
            """cmake_minimum_required project add_library add_executable target_link_libraries
            target_include_directories target_compile_options find_library find_package
            set include_directories link_directories install option message if elseif else endif
            foreach endforeach function endfunction macro endmacro"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true, caseInsensitive = true
    )

    private val dockerfile = LanguageSpec(
        id = "dockerfile", displayName = "Dockerfile", extensions = listOf("dockerfile"),
        keywords = kws(
            """FROM RUN CMD LABEL MAINTAINER EXPOSE ENV ADD COPY ENTRYPOINT VOLUME USER WORKDIR ARG
            ONBUILD STOPSIGNAL HEALTHCHECK SHELL AS"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true, caseInsensitive = true
    )

    private val protobuf = LanguageSpec(
        id = "protobuf", displayName = "Protobuf", extensions = listOf("proto", "graphql", "gql"),
        keywords = kws(
            """syntax package import option message enum service rpc returns repeated optional
            required oneof reserved extend extensions map stream query mutation subscription type
            input scalar interface union fragment schema"""),
        types = kws("""double float int32 int64 uint32 uint64 sint32 sint64 fixed32 fixed64 sfixed32
            sfixed64 bool string bytes ID String Int Boolean""")
    )

    private val scala = LanguageSpec(
        id = "scala", displayName = "Scala", extensions = listOf("scala", "sc"),
        keywords = kws(
            """abstract case catch class def do else extends false final finally for forSome if
            implicit import lazy match new null object override package private protected return
            sealed super this throw trait try true type val var while with yield given using enum
            export opaque inline transparent"""),
        types = kws("""Int Long Double Float Boolean Char String Unit List Map Set Option Either
            Future Try Array Seq Vector""")
    )

    private val haskell = LanguageSpec(
        id = "haskell", displayName = "Haskell", extensions = listOf("hs", "lhs"),
        keywords = kws(
            """case class data default deriving do else if import in infix infixl infixr instance
            let module newtype of then type where forall foreign family"""),
        types = kws("""Int Integer Float Double Bool Char String Maybe Either IO List Map Set"""),
        lineComments = listOf("--"), blockCommentStart = "{-", blockCommentEnd = "-}",
        annotationPrefix = null
    )

    private val elixir = LanguageSpec(
        id = "elixir", displayName = "Elixir", extensions = listOf("ex", "exs"),
        keywords = kws(
            """def defp defmodule defmacro defstruct defprotocol defimpl defdelegate do end fn
            case cond if unless with for receive try rescue catch after raise quote unquote import
            require use alias when and or not in nil true false"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val erlang = LanguageSpec(
        id = "erlang", displayName = "Erlang", extensions = listOf("erl", "hrl"),
        keywords = kws(
            """after begin case catch cond end fun if let of query receive try when and or xor not
            bnot div rem band bor bxor bsl bsr"""),
        lineComments = listOf("%"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val clojure = LanguageSpec(
        id = "clojure", displayName = "Clojure", extensions = listOf("clj", "cljs", "cljc", "edn"),
        keywords = kws(
            """def defn defmacro defmulti defmethod defprotocol defrecord deftype ns let fn if do
            loop recur when cond case and or not quote var try catch finally throw new set! monitor-enter
            monitor-exit import require use refer"""),
        lineComments = listOf(";"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val r = LanguageSpec(
        id = "r", displayName = "R", extensions = listOf("r", "rmd"),
        keywords = kws(
            """if else repeat while function for in next break TRUE FALSE NULL Inf NaN NA library
            require return"""),
        types = kws("""numeric character logical integer complex list data.frame matrix vector"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val julia = LanguageSpec(
        id = "julia", displayName = "Julia", extensions = listOf("jl"),
        keywords = kws(
            """baremodule begin break catch const continue do else elseif end export finally for
            function global if import let local macro module quote return struct try using while
            abstract type mutable primitive where"""),
        types = kws("""Int Int64 Float64 Bool String Char Vector Matrix Array Dict Tuple Any"""),
        lineComments = listOf("#"), blockCommentStart = "#=", blockCommentEnd = "=#",
        annotationPrefix = '@', lineOriented = true
    )

    private val matlab = LanguageSpec(
        id = "matlab", displayName = "MATLAB", extensions = listOf("m"),
        keywords = kws(
            """break case catch classdef continue else elseif end for function global if otherwise
            parfor persistent return spmd switch try while"""),
        types = kws("""double single int8 int16 int32 int64 uint8 logical char string cell struct
            table"""),
        lineComments = listOf("%"), blockCommentStart = "%{", blockCommentEnd = "%}",
        annotationPrefix = null, lineOriented = true
    )

    private val fortran = LanguageSpec(
        id = "fortran", displayName = "Fortran", extensions = listOf("f", "f90", "f95", "f03", "for"),
        keywords = kws(
            """program module subroutine function end if then else elseif do while select case
            implicit none integer real complex logical character dimension allocatable pointer
            intent in out inout call return contains use only public private parameter"""),
        lineComments = listOf("!"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true, caseInsensitive = true
    )

    private val cobol = LanguageSpec(
        id = "cobol", displayName = "COBOL", extensions = listOf("cob", "cbl", "cpy"),
        keywords = kws(
            """IDENTIFICATION DIVISION PROGRAM-ID ENVIRONMENT DATA WORKING-STORAGE PROCEDURE
            SECTION PERFORM MOVE TO DISPLAY ACCEPT STOP RUN IF ELSE END-IF EVALUATE WHEN END-EVALUATE
            COMPUTE ADD SUBTRACT MULTIPLY DIVIDE GIVE PIC VALUE OPEN CLOSE READ WRITE CALL EXIT"""),
        lineComments = listOf("*"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true, caseInsensitive = true
    )

    private val pascal = LanguageSpec(
        id = "pascal", displayName = "Pascal", extensions = listOf("pas", "pp", "dpr"),
        keywords = kws(
            """and array begin case const div do downto else end file for function goto if in label
            mod nil not of or packed procedure program record repeat set then to type until var
            while with unit interface implementation uses class object constructor destructor
            property private public protected published"""),
        types = kws("""Integer LongInt Real Double Single Boolean Char String Byte Word Cardinal"""),
        blockCommentStart = "{", blockCommentEnd = "}", annotationPrefix = null, caseInsensitive = true
    )

    private val vb = LanguageSpec(
        id = "vb", displayName = "Visual Basic", extensions = listOf("vb", "bas", "vbs", "vbnet"),
        keywords = kws(
            """AddHandler AddressOf Alias And AndAlso As Boolean ByRef Byte ByVal Call Case Catch CBool
            CByte CChar CDate CDbl CDec Char CInt Class CLng CObj Const Continue CSByte CShort CSng
            CStr CType CUInt CULng CUShort Date Decimal Declare Default Delegate Dim DirectCast Do
            Double Each Else ElseIf End EndIf Enum Erase Error Event Exit False Finally For Friend
            Function Get GetType Global GoSub GoTo Handles If Implements Imports In Inherits Integer
            Interface Is IsNot Let Lib Like Long Loop Me Mod Module MustInherit MustOverride MyBase
            MyClass Namespace Narrowing New Next Not Nothing NotInheritable NotOverridable Object
            Of On Operator Option Optional Or OrElse Out Overloads Overridable Overrides ParamArray
            Partial Private Property Protected Public RaiseEvent ReadOnly ReDim REM RemoveHandler
            Resume Return SByte Select Set Shadows Shared Short Single Static Step Stop String
            Structure Sub SyncLock Then Throw To True Try TryCast TypeOf UInteger ULong UShort Using
            Variant Wend When While Widening With WithEvents WriteOnly Xor"""),
        lineComments = listOf("'"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, caseInsensitive = true
    )

    private val assembly = LanguageSpec(
        id = "assembly", displayName = "Assembly", extensions = listOf("asm", "s", "S"),
        keywords = kws(
            """mov movq movl add sub mul div inc dec and or xor not shl shr cmp jmp je jne jg jl jge
            jle call ret push pop lea nop hlt int syscall section global extern db dw dd dq equ
            times org bits org"""),
        types = kws("""rax rbx rcx rdx rsi rdi rbp rsp r8 r9 r10 r11 r12 r13 r14 r15 eax ebx ecx
            edx al bl ax bx"""),
        lineComments = listOf(";", "#", "//"), blockCommentStart = "/*", blockCommentEnd = "*/",
        annotationPrefix = null
    )

    private val verilog = LanguageSpec(
        id = "verilog", displayName = "Verilog", extensions = listOf("v", "sv", "vh"),
        keywords = kws(
            """module endmodule input output inout wire reg logic always always_ff always_comb
            initial assign begin end if else case endcase for while repeat function endfunction
            task endtask parameter localparam posedge negedge generate endgenerate"""),
        types = kws("""bit byte int integer real time signed unsigned""")
    )

    private val vhdl = LanguageSpec(
        id = "vhdl", displayName = "VHDL", extensions = listOf("vhd", "vhdl"),
        keywords = kws(
            """library use entity architecture is begin end port map generic in out inout signal
            constant variable process if then else elsif case when loop for while generate component
            package body function procedure return"""),
        types = kws("""std_logic std_logic_vector integer natural boolean bit bit_vector signed
            unsigned"""),
        lineComments = listOf("--"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, caseInsensitive = true
    )

    private val solidity = LanguageSpec(
        id = "solidity", displayName = "Solidity", extensions = listOf("sol"),
        keywords = kws(
            """pragma import contract interface library function modifier event struct enum mapping
            public private external internal pure view payable memory storage calldata returns return
            if else for while do break continue throw emit new delete try catch constructor fallback
            receive immutable constant override virtual abstract is using"""),
        types = kws("""address bool string bytes uint uint8 uint16 uint32 uint64 uint128 uint256
            int int8 int256 byte""")
    )

    private val zig = LanguageSpec(
        id = "zig", displayName = "Zig", extensions = listOf("zig"),
        keywords = kws(
            """const var fn pub use test if else while for switch break continue return defer errdefer
            try catch unreachable asm comptime inline export extern struct enum union opaque packed
            align linksection threadlocal allowzero volatile async await suspend resume nosuspend
            anytype anyframe"""),
        types = kws("""i8 i16 i32 i64 i128 u8 u16 u32 u64 u128 usize isize f16 f32 f64 f128 bool void
            noreturn type anyerror""")
    )

    private val nim = LanguageSpec(
        id = "nim", displayName = "Nim", extensions = listOf("nim", "nims"),
        keywords = kws(
            """proc func method iterator template macro type object enum tuple ref ptr var let const
            if elif else when case of for while block break continue return yield discard import
            export from include try except finally raise defer static echo"""),
        types = kws("""int int8 int16 int32 int64 uint float float32 float64 bool char string seq array
            set table"""),
        lineComments = listOf("#"), blockCommentStart = "#[", blockCommentEnd = "]#",
        annotationPrefix = null, lineOriented = true
    )

    private val crystal = LanguageSpec(
        id = "crystal", displayName = "Crystal", extensions = listOf("cr"),
        keywords = kws(
            """abstract alias annotation as asm begin break case class def do else elsif end ensure
            enum extend for fun if in include instance_sizeof is lib macro module next of out
            pointerof private protected require rescue return select self sizeof struct super then
            type typeof union unless until verbatim when while with yield"""),
        types = kws("""Int Int8 Int16 Int32 Int64 UInt8 Float32 Float64 Bool Char String Array Hash
            Nil Symbol"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = '@', lineOriented = true
    )

    private val ocaml = LanguageSpec(
        id = "ocaml", displayName = "OCaml", extensions = listOf("ml", "mli"),
        keywords = kws(
            """and as assert begin class constraint do done downto else end exception external false
            for fun function functor if in include inherit initializer lazy let match method module
            mutable new nonrec object of open or private rec sig struct then to true try type val
            virtual when while with"""),
        types = kws("""int float bool char string unit list array option ref bytes"""),
        blockCommentStart = "(*", blockCommentEnd = "*)", annotationPrefix = null
    )

    private val fsharp = LanguageSpec(
        id = "fsharp", displayName = "F#", extensions = listOf("fs", "fsi", "fsx"),
        keywords = kws(
            """abstract and as assert base begin class default delegate do done downcast downto elif
            else end exception extern false finally for fun function global if in inherit inline
            interface internal lazy let match member module mutable namespace new not null of open
            or override private public rec return sig static struct then to true try type upcast
            use val void when while with yield"""),
        types = kws("""int int64 float float32 decimal bool char string list array option seq Map Set""")
    )

    private val tex = LanguageSpec(
        id = "tex", displayName = "LaTeX", extensions = listOf("tex", "latex", "bib"),
        keywords = kws(
            """documentclass usepackage begin end section subsection subsubsection paragraph label
            ref cite caption includegraphics item textbf textit emph frac sqrt sum int left right
            newcommand renewcommand def maketitle tableofcontents appendix bibliography"""),
        lineComments = listOf("%"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val dockerIgnoreLike = LanguageSpec(
        id = "ignore", displayName = "Ignore", extensions = listOf("gitignore", "dockerignore", "ignore"),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )

    private val dlang = LanguageSpec(
        id = "d", displayName = "D", extensions = listOf("d", "di"),
        keywords = kws("""abstract alias align asm assert auto body bool break case cast catch class
        const continue debug default delegate delete deprecated do double else enum export extern
        final finally float for foreach foreach_reverse function goto if immutable import in inout
        int interface invariant is lazy long macro mixin module new nothrow null out override
        package pragma private protected public pure real ref return scope shared short static
        struct super switch synchronized template this throw try typedef typeid typeof ubyte
        ucent uint ulong union unittest ushort version void volatile wchar while with __gshared
        __traits"""),
        types = kws("""string wstring dstring size_t ptrdiff_t Object Exception Throwable""")
    )

    private val vala = LanguageSpec(
        id = "vala", displayName = "Vala", extensions = listOf("vala", "vapi"),
        keywords = kws("""abstract as async base break case catch class const construct continue
        default delegate delete do dynamic else enum errordomain extern false finally for foreach
        get if in inline interface internal is lock loop namespace new null out override owned
        private protected public ref return set signal sizeof static struct switch this throw
        throws true try typeof unowned using value var virtual void volatile weak while yield
        get set"""),
        types = kws("""int int8 int16 int32 int64 uint uint8 uint16 uint32 uint64 float double bool
        char string void unichar size_t Object GLib List Array HashMap""")
    )

    private val ada = LanguageSpec(
        id = "ada", displayName = "Ada", extensions = listOf("adb", "ads", "ada"),
        keywords = kws("""abort abs abstract accept access aliased all array at begin body case
        constant declare delay delta digits do else elsif end entry exception exit for function
        generic goto if in interface is limited loop mod new not null of or others out overriding
        package pragma private procedure protected raise range record rem renames requeue return
        reverse select separate some subtype synchronized tagged task terminate then type until
        use when while with xor"""),
        types = kws("""Integer Natural Positive Float Boolean Character String Duration Time"""),
        lineComments = listOf("--"), blockCommentStart = null, blockCommentEnd = null,
        caseInsensitive = true, annotationPrefix = null
    )

    private val nix = LanguageSpec(
        id = "nix", displayName = "Nix", extensions = listOf("nix"),
        keywords = kws("""assert else if in inherit let or rec then with import builtins derivation
        map filter foldl concatStringsSep toString throw abort"""),
        types = kws("""true false null int float string path list attrs set"""),
        lineComments = listOf("#"), blockCommentStart = "/*", blockCommentEnd = "*/",
        annotationPrefix = null
    )

    private val hcl = LanguageSpec(
        id = "hcl", displayName = "HCL / Terraform", extensions = listOf("tf", "tfvars", "hcl", "nomad"),
        keywords = kws("""resource data variable output module provider terraform locals backend
        count for_each depends_on lifecycle provisioner dynamic content when if else for in
        true false null"""),
        types = kws("""string number bool list map object set any tuple"""),
        lineComments = listOf("#", "//"), annotationPrefix = null
    )

    private val batch = LanguageSpec(
        id = "batch", displayName = "Batch", extensions = listOf("bat", "cmd"),
        keywords = kws("""call cd chdir cls copy del dir echo else endlocal erase exit for goto if
        md mkdir move path pause popd prompt pushd rd rem ren rename rmdir set setlocal shift
        start time title type verify vol"""),
        types = kws("""errorlevel cmdextversion defined exist not"""),
        lineComments = listOf("rem", "::"), blockCommentStart = null, blockCommentEnd = null,
        caseInsensitive = true, annotationPrefix = null
    )

    private val awk = LanguageSpec(
        id = "awk", displayName = "Awk", extensions = listOf("awk"),
        keywords = kws("""BEGIN END BEGINFILE ENDFILE break continue delete do else exit for
        function getline if in next nextfile print printf return while"""),
        types = kws("""ARGC ARGV CONVFMT ENVIRON FILENAME FNR FS NF NR OFMT OFS ORS RLENGTH RS RSTART
        SUBSEP length substr index split sub gsub match sprintf sin cos atan2 exp log sqrt int rand
        srand tolower toupper system close fflush"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null
    )

    private val tcl = LanguageSpec(
        id = "tcl", displayName = "Tcl", extensions = listOf("tcl", "tk"),
        keywords = kws("""after append array break case catch continue default else elseif error
        eval exec exit expr for foreach global if incr namespace proc puts regexp regsub return
        set source switch then unset uplevel variable while"""),
        types = kws("""string list dict integer double boolean"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null
    )

    private val shader = LanguageSpec(
        id = "glsl", displayName = "GLSL / Shader",
        extensions = listOf("glsl", "vert", "frag", "comp", "geom", "tesc", "tese", "hlsl", "wgsl", "metal", "shader"),
        keywords = kws("""attribute const uniform varying buffer shared coherent volatile restrict
        readonly writeonly layout centroid flat smooth noperspective patch sample break continue
        do for while switch case default if else discard return struct in out inout float double
        int uint bool void vec2 vec3 vec4 ivec2 ivec3 ivec4 uvec2 uvec3 uvec4 bvec2 bvec3 bvec4
        mat2 mat3 mat4 mat2x2 mat3x3 mat4x4 sampler2D samplerCube precision highp mediump lowp
        fn let var struct impl trait vertex fragment compute"""),
        types = kws("""texture texture2D textureCube mix clamp normalize dot cross length reflect
        refract pow exp log sqrt abs sin cos tan atan min max step smoothstep fract floor ceil
        mod fma""")
    )

    private val elm = LanguageSpec(
        id = "elm", displayName = "Elm", extensions = listOf("elm"),
        keywords = kws("""module where import exposing as port type alias if then else case of let
        in infix infixl infixr effect command subscription program"""),
        types = kws("""Int Float Bool String Char List Maybe Result Dict Set Cmd Sub Program Html"""),
        lineComments = listOf("--"), blockCommentStart = "{-", blockCommentEnd = "-}",
        annotationPrefix = null
    )

    private val haxe = LanguageSpec(
        id = "haxe", displayName = "Haxe", extensions = listOf("hx", "hxml"),
        keywords = kws("""abstract break case cast catch class continue default do dynamic else
        enum extends extern final for function if implements import inline interface macro new
        operator overload override package private public return static switch this throw trace
        try typedef untyped using var while"""),
        types = kws("""Int Float Bool String Array Map Void Dynamic Null Any Iterator""")
    )

    private val odin = LanguageSpec(
        id = "odin", displayName = "Odin", extensions = listOf("odin"),
        keywords = kws("""asm auto_cast bit_field break case cast context continue defer distinct do
        dynamic else enum fallthrough for foreign if import in map matrix not_in or_else package
        proc return struct switch transmute typeid union using when where while"""),
        types = kws("""bool b8 b16 b32 b64 int i8 i16 i32 i64 uint u8 u16 u32 u64 uintptr f16 f32 f64
        complex64 complex128 rawptr string rune any typeid""")
    )

    private val gdscript = LanguageSpec(
        id = "gdscript", displayName = "GDScript", extensions = listOf("gd"),
        keywords = kws("""and as assert await break breakpoint class class_name const continue elif
        else enum extends for func if in is match namespace not or pass preload return self
        signal static super tool var while yield"""),
        types = kws("""bool int float String Vector2 Vector3 Array Dictionary Node Node2D Node3D
        Resource Color Transform2D Transform3D"""),
        lineComments = listOf("#"), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = '@'
    )

    /** 未知扩展名的兜底：保证任何文件都有基本的字符串/注释/数字着色。 */
    private val generic = LanguageSpec(
        id = "generic", displayName = "代码",
        extensions = listOf(),
        keywords = kws("""if else for while do switch case break continue return function func def fn
        class struct enum interface impl trait extends implements import from export package
        namespace using include require module public private protected static const let var val
        new delete this self super true false null nil none and or not in is as try catch finally
        throw throws async await yield match when then end begin"""),
        types = kws("""int long short byte float double bool boolean char string void any object array
        list map set dict tuple vector"""),
        lineComments = listOf("//", "#"), blockCommentStart = "/*", blockCommentEnd = "*/"
    )

    private val plain = LanguageSpec(
        id = "plain", displayName = "纯文本", extensions = listOf("txt", "log", "csv", "tsv"),
        lineComments = listOf(), blockCommentStart = null, blockCommentEnd = null,
        annotationPrefix = null, lineOriented = true
    )


    // ------------------------------------------------------------------
    // 扩展语言（用简写构造，避免每门语言都写一长串命名参数）
    // ------------------------------------------------------------------
    private fun lang(
        id: String,
        name: String,
        exts: List<String>,
        kw: String,
        types: String = "",
        line: List<String> = listOf("//"),
        blockStart: String? = "/*",
        blockEnd: String? = "*/",
        anno: Char? = null,
        markup: Boolean = false,
        css: Boolean = false,
        pre: Boolean = false,
        lineOriented: Boolean = false,
        ci: Boolean = false
    ) = LanguageSpec(
        id = id, displayName = name, extensions = exts,
        keywords = kws(kw), types = kws(types),
        lineComments = line, blockCommentStart = blockStart, blockCommentEnd = blockEnd,
        annotationPrefix = anno, caseInsensitive = ci, markup = markup, css = css,
        preprocessor = pre, lineOriented = lineOriented
    )

    private val vlang = lang("vlang", "V", listOf("v"),
        "fn struct enum interface union mut const pub module import return if else for in match or and not none true false go defer spawn shared atomic sizeof typeof")

    private val nginx = lang("nginx", "Nginx", listOf("nginx"),
        "server location listen server_name root index proxy_pass proxy_set_header upstream include return rewrite try_files gzip ssl_certificate ssl_certificate_key client_max_body_size",
        line = listOf("#"), blockStart = null, blockEnd = null, lineOriented = true)

    private val apache = lang("apache", "Apache", listOf("htaccess", "htpasswd"),
        "RewriteEngine RewriteRule RewriteCond Directory DocumentRoot ServerName ServerAlias AllowOverride Require Order Deny Allow Options Indexes FollowSymLinks ErrorDocument",
        line = listOf("#"), blockStart = null, blockEnd = null, lineOriented = true)

    private val ini = lang("ini", "INI / 配置", listOf("ini", "cfg", "conf", "properties", "env", "prefs"),
        "true false yes no on off null",
        line = listOf("#", ";"), blockStart = null, blockEnd = null, lineOriented = true)

    private val starlark = lang("starlark", "Starlark / Bazel", listOf("bzl", "star"),
        "def return if else for in load package rule attr select glob deps srcs visibility name",
        line = listOf("#"), blockStart = null, blockEnd = null, lineOriented = true)

    private val meson = lang("meson", "Meson", listOf("meson"),
        "project executable library dependency declare_dependency subdir if else elif endif foreach endforeach option get_option",
        line = listOf("#"), blockStart = null, blockEnd = null, lineOriented = true)

    private val blade = lang("blade", "Blade", listOf("blade"),
        "extends section endsection yield include if endif else elseif foreach endforeach forelse endforelse while endwhile switch endswitch case break default php endphp",
        markup = true)

    private val vim = lang("vim", "Vim script", listOf("vim", "vimrc"),
        "let set function endfunction if endif else elseif for endfor while endwhile return call execute autocmd command map nmap nnoremap inoremap silent echo",
        line = listOf("\""), blockStart = null, blockEnd = null, lineOriented = true)

    private val extras: List<LanguageSpec> = listOf(
        vlang, nginx, apache, ini, starlark, meson, blade, vim,
        lang("vue", "Vue", listOf("vue"),
            "template script setup style props emits ref computed watch mounted methods data components",
            markup = true),
        lang("svelte", "Svelte", listOf("svelte"),
            "script style export let onMount onDestroy reactive props component slot each if await",
            markup = true),
        lang("astro", "Astro", listOf("astro"),
            "frontmatter layout component props slot island client load",
            markup = true),
        lang("jsx", "JSX", listOf("jsx"),
            "import from export default function const let var return if else for while class extends super this new async await try catch finally throw typeof instanceof in of yield switch case break continue do delete void"),
        lang("tsx", "TSX", listOf("tsx"),
            "import from export default function const let var return if else for while class extends implements interface type enum namespace declare abstract public private protected readonly async await try catch finally throw as satisfies keyof typeof infer never unknown any string number boolean object symbol"),
        lang("graphql", "GraphQL", listOf("graphql", "gql"),
            "query mutation subscription fragment on schema type interface union enum input scalar directive extend implements repeatable",
            line = listOf("#"), blockStart = null, blockEnd = null, lineOriented = true),
        lang("thrift", "Thrift", listOf("thrift"),
            "namespace include typedef enum senum const struct union exception service extends throws required optional oneway"),
        lang("wat", "WebAssembly", listOf("wat", "wast"),
            "module func param result local global memory table data elem export import start type call block loop if then else end br br_if return drop i32 i64 f32 f64 v128",
            line = listOf(";;"), blockStart = "(;", blockEnd = ";)"),
        lang("llvm", "LLVM IR", listOf("ll"),
            "define declare global constant global align attributes target triple datalayout ret br switch phi call alloca load store getelementptr icmp fcmp add sub mul sdiv udiv srem frem and or xor shl lshr ashr trunc zext sext fptrunc fpext bitcast ptrtoint inttoptr select label void i1 i8 i16 i32 i64 float double ptr",
            line = listOf(";"), blockStart = null, blockEnd = null, lineOriented = true),
        lang("cuda", "CUDA", listOf("cu", "cuh"),
            "__global__ __device__ __host__ __shared__ __constant__ __managed__ __restrict__ __launch_bounds__ blockIdx threadIdx blockDim gridDim syncthreads atomicAdd if else for while do return break continue switch case struct class template typename const static extern inline"),
        lang("opencl", "OpenCL", listOf("cl"),
            "__kernel __global __local __constant __private __read_only __write_only get_global_id get_local_id get_group_id barrier if else for while return float2 float3 float4 int2 int4 uint4"),
        lang("processing", "Processing", listOf("pde"),
            "setup draw size background fill stroke noFill noStroke rect ellipse line point text image loadImage if else for while void int float boolean String color PVector map constrain random"),
        lang("plsql", "PL/SQL", listOf("pls", "pks", "pkb", "plb"),
            "declare begin end exception if then else elsif loop for while return is as procedure function package body trigger cursor record type rowtype create or replace select insert update delete from where into values commit rollback raise when others",
            line = listOf("--"), blockStart = "/*", blockEnd = "*/", ci = true),
        lang("hive", "HiveQL", listOf("hql"),
            "select from where group by order having join left right full outer inner on insert overwrite into table create external partitioned clustered stored as load data inpath location format delimited fields terminated lines",
            line = listOf("--"), ci = true),
        lang("cypher", "Cypher", listOf("cql"),
            "match return where create merge delete detach set remove with unwind optional call yield order by limit skip as distinct union all exists in collect count"),
        lang("sparql", "SPARQL", listOf("rq", "sparql"),
            "select construct describe ask where filter optional union minus graph service bind values order by limit offset distinct prefix base from named insert delete data"),
        lang("prolog", "Prolog", listOf("pro", "prolog"),
            "is not mod div rem true fail repeat halt assert retract consult write nl member append length",
            line = listOf("%"), blockStart = "/*", blockEnd = "*/", lineOriented = false),
        lang("scheme", "Scheme", listOf("scm", "ss"),
            "define lambda let letrec if cond case and or not begin set display newline car cdr cons list null pair vector map for-each apply call/cc",
            line = listOf(";"), blockStart = "#|", blockEnd = "|#"),
        lang("racket", "Racket", listOf("rkt"),
            "define lambda let let* letrec if cond case and or not begin set! display newline car cdr cons list null? pair? vector map for/list struct module require provide",
            line = listOf(";"), blockStart = "#|", blockEnd = "|#"),
        lang("lisp", "Common Lisp", listOf("lisp", "lsp", "cl"),
            "defun defmacro defvar defparameter defclass defmethod lambda let let* if cond case and or not progn setq setf format loop dolist dotimes car cdr cons list append mapcar funcall",
            line = listOf(";"), blockStart = "#|", blockEnd = "|#", ci = true),
        lang("elisp", "Emacs Lisp", listOf("el"),
            "defun defmacro defvar defcustom setq setq-default let let* if cond when unless while dolist dotimes lambda function mapcar add-hook provide require interactive save-excursion with-temp-buffer",
            line = listOf(";"), blockStart = null, blockEnd = null),
        lang("smalltalk", "Smalltalk", listOf("st"),
            "self super nil true false ifTrue ifFalse whileTrue do collect select reject inject into new class instanceVariableNames methods subclass",
            line = listOf("\""), blockStart = null, blockEnd = null),
        lang("forth", "Forth", listOf("fth", "4th", "forth"),
            "dup drop swap over rot if else then begin until while repeat do loop variable constant colon semicolon emit cr",
            line = listOf("\\"), blockStart = "(", blockEnd = ")"),
        lang("coffee", "CoffeeScript", listOf("coffee"),
            "if else unless then for while until loop switch when class extends super new return throw try catch finally import export default function do is isnt and or not yes no null undefined this",
            line = listOf("#"), blockStart = "###", blockEnd = "###", lineOriented = true),
        lang("rescript", "ReScript", listOf("res", "resi"),
            "let type module open include external if else switch for while try catch exception async await promise rec and as"),
        lang("purescript", "PureScript", listOf("purs"),
            "module import where data newtype type class instance derive if then else case of let in do ado foreign effect forall"),
        lang("idris", "Idris", listOf("idr", "idris"),
            "module import where data record interface implementation let in case of if then else do pure total partial proof rewrite with"),
        lang("agda", "Agda", listOf("agda"),
            "module open import data record where let in case of if then else postulate field constructor mutual abstract instance postulate"),
        lang("lean", "Lean", listOf("lean"),
            "theorem lemma def example namespace open section end import variable constant axiom inductive structure class instance where by have show from fun match with do if then else let in"),
        vlang,
        lang("mojo", "Mojo", listOf("mojo"),
            "fn struct trait var let return if else for while in match with import from alias owned borrowed inout raises async await True False None self"),
        lang("gleam", "Gleam", listOf("gleam"),
            "pub fn type opaque import as let case of if todo panic use external const echo"),
        lang("hare", "Hare", listOf("ha"),
            "fn let const def type export use static if else for while switch match return break continue defer yield alloc free append delete len"),
        lang("motoko", "Motoko", listOf("mo"),
            "actor module import public private shared query async await func let var type class stable if else for while loop switch case return debug"),
        lang("cairo", "Cairo", listOf("cairo"),
            "fn let mut const struct enum trait impl mod use pub if else match for while loop return felt252 u8 u16 u32 u64 u128 usize"),
        lang("move", "Move", listOf("move"),
            "module script use fun struct resource public entry let mut if else while loop return abort borrow_global move_from acquire copy drop store key has"),
        lang("vyper", "Vyper", listOf("vy"),
            "def event struct interface public external view pure payable returns if else for while assert raise self msg block"),
        lang("apex", "Apex", listOf("cls", "trigger"),
            "public private protected global static final class interface trigger if else for while do switch when try catch finally throw new return this super virtual override abstract with sharing without sharing insert update upsert delete undelete"),
        lang("abap", "ABAP", listOf("abap"),
            "report program data types constants parameters select from into where loop endloop if else endif do enddo case when endcase write concatenate append clear perform form endform",
            line = listOf("*", "\""), blockStart = null, blockEnd = null, ci = true, lineOriented = true),
        nginx,
        apache,
        lang("systemd", "systemd", listOf("service", "timer", "socket", "target", "mount"),
            "Unit Service Install ExecStart ExecStop ExecReload Restart RestartSec User Group WorkingDirectory Environment EnvironmentFile WantedBy Description After Before Type OnCalendar Persistent",
            line = listOf("#", ";"), blockStart = null, blockEnd = null, lineOriented = true),
        ini,
        lang("diff", "Diff / Patch", listOf("diff", "patch"),
            "diff index --- +++ @@",
            line = listOf(), blockStart = null, blockEnd = null, lineOriented = true),
        starlark,
        meson,
        lang("ninja", "Ninja", listOf("ninja"),
            "rule build default include subninja pool command description deps depfile",
            line = listOf("#"), blockStart = null, blockEnd = null, lineOriented = true),
        lang("jinja", "Jinja2", listOf("j2", "jinja", "jinja2", "njk"),
            "for endfor if endif else elif set endset block endblock extends include import macro endmacro call filter raw endraw with endwith",
            markup = true),
        lang("twig", "Twig", listOf("twig"),
            "for endfor if endif else elseif set block endblock extends include import macro endmacro embed endembed with endwith",
            markup = true),
        blade,
        lang("liquid", "Liquid", listOf("liquid"),
            "if endif else elsif for endfor assign capture endcapture include render case endcase when unless endunless comment endcomment",
            markup = true),
        lang("handlebars", "Handlebars", listOf("hbs", "handlebars", "mustache"),
            "if unless each with lookup log partial blockHelperMissing helperMissing",
            markup = true),
        lang("pug", "Pug", listOf("pug", "jade"),
            "if else each for while case when default mixin include extends block append prepend",
            line = listOf("//-"), blockStart = null, blockEnd = null, lineOriented = true),
        lang("razor", "Razor", listOf("cshtml", "razor", "cshtml.cs"),
            "model using namespace if else foreach for while switch case break return html raw partial section functions code inherit inject",
            markup = true),
        lang("applescript", "AppleScript", listOf("applescript", "scpt"),
            "tell end if then else repeat exit return set to on of in with property global script handler display dialog",
            line = listOf("--"), blockStart = "(*", blockEnd = "*)", ci = true),
        lang("autohotkey", "AutoHotkey", listOf("ahk"),
            "if else loop while for return break continue goto gosub send sendinput click sleep run msgbox gui hotkey function global local static byref",
            line = listOf(";"), blockStart = "/*", blockEnd = "*/", ci = true),
        lang("gml", "GameMaker", listOf("gml"),
            "var globalvar if else for while do until repeat switch case default break continue exit return function with create step draw alarm begin end and or not div mod"),
        lang("stata", "Stata", listOf("do", "ado"),
            "if else foreach forvalues while program end generate replace regress summarize tabulate merge append use save clear set local global display return",
            line = listOf("*", "//"), blockStart = "/*", blockEnd = "*/", ci = true, lineOriented = true),
        lang("sas", "SAS", listOf("sas"),
            "data set run proc where by class model output input infile put if then else do end retain merge libname format informat",
            line = listOf("*"), blockStart = "/*", blockEnd = "*/", ci = true, lineOriented = true),
        lang("gnuplot", "Gnuplot", listOf("gp", "plt"),
            "set unset plot splot with title using range style terminal output if else while load call",
            line = listOf("#"), blockStart = null, blockEnd = null, lineOriented = true),
        lang("graphviz", "Graphviz", listOf("dot", "gv"),
            "digraph graph subgraph node edge strict rankdir label shape style color fontname",
            line = listOf("//", "#"), blockStart = "/*", blockEnd = "*/"),
        lang("plantuml", "PlantUML", listOf("puml", "plantuml", "iuml"),
            "actor participant boundary control entity database queue class interface component package namespace note start stop if then else endif while endwhile fork repeat",
            line = listOf("'"), blockStart = "/'", blockEnd = "'/"),
        lang("mermaid", "Mermaid", listOf("mmd", "mermaid"),
            "graph flowchart sequenceDiagram classDiagram stateDiagram erDiagram gantt pie subgraph participant actor loop alt else end",
            line = listOf("%%"), blockStart = null, blockEnd = null, lineOriented = true),
        lang("jsonnet", "Jsonnet", listOf("jsonnet", "libsonnet"),
            "local import importstr function if then else for in self super error assert tailstrict"),
        lang("cue", "Cue", listOf("cue"),
            "package import let if for in close bottom null true false string int float bool struct list"),
        lang("dhall", "Dhall", listOf("dhall"),
            "let in if then else merge toMap assert forall using missing import as Text Natural Integer Bool List Optional"),
        lang("asciidoc", "AsciiDoc", listOf("adoc", "asciidoc"),
            "include image link footnote NOTE TIP IMPORTANT WARNING CAUTION",
            line = listOf("//"), blockStart = "////", blockEnd = "////", lineOriented = true),
        lang("rst", "reStructuredText", listOf("rst"),
            "code note warning tip important seealso math image figure table csv-table",
            line = listOf(".."), blockStart = null, blockEnd = null, lineOriented = true),
        lang("org", "Org", listOf("org"),
            "BEGIN_SRC END_SRC BEGIN_EXAMPLE END_EXAMPLE TODO DONE property",
            line = listOf("# "), blockStart = null, blockEnd = null, lineOriented = true),
        vim,
        lang("renpy", "Ren'Py", listOf("rpy"),
            "label menu jump call scene show hide with play stop pause if elif else while return python init image define default transform",
            line = listOf("#"), blockStart = null, blockEnd = null, lineOriented = true),
        lang("reason", "ReasonML", listOf("re", "rei"),
            "let type module open include external if else switch for while try catch exception rec and as"),
        lang("reg", "注册表", listOf("reg"),
            "Windows Registry Editor Version HKEY_LOCAL_MACHINE HKEY_CURRENT_USER HKEY_CLASSES_ROOT",
            line = listOf(";"), blockStart = null, blockEnd = null, lineOriented = true)
    )

    val all: List<LanguageSpec> = listOf(
        kotlin, java, c, cpp, csharp, objc, swift, go, rust, python,
        js, ts, dart, php, ruby, perl, lua, shell, powershell, sql,
        html, xml, css, json, yaml, toml, markdown, gradle, groovy, makefile,
        cmake, dockerfile, protobuf, scala, haskell, elixir, erlang, clojure, r, julia,
        matlab, fortran, cobol, pascal, vb, assembly, verilog, vhdl, solidity, zig,
        nim, crystal, ocaml, fsharp, tex, dockerIgnoreLike, plain,
        dlang, vala, ada, nix, hcl, batch, awk, tcl, shader, elm, haxe, odin, gdscript
    ) + extras

    private val byExtension: Map<String, LanguageSpec> = buildMap {
        all.forEach { spec ->
            spec.extensions.forEach { ext ->
                put(ext.lowercase(), spec)
            }
        }
    }

    private val byFileName: Map<String, LanguageSpec> = mapOf(
        "dockerfile" to dockerfile,
        "makefile" to makefile,
        "gnumakefile" to makefile,
        "cmakelists.txt" to cmake,
        "rakefile" to ruby,
        "gemfile" to ruby,
        "podfile" to ruby,
        "build.gradle" to gradle,
        "settings.gradle" to gradle,
        "gradle.properties" to toml,
        ".gitignore" to dockerIgnoreLike,
        ".dockerignore" to dockerIgnoreLike,
        ".editorconfig" to toml,
        "nginx.conf" to nginx,
        "httpd.conf" to apache,
        ".htaccess" to apache,
        "build" to starlark,
        "workspace" to starlark,
        "build.bazel" to starlark,
        "workspace.bazel" to starlark,
        "meson.build" to meson,
        "meson_options.txt" to meson,
        "justfile" to shell,
        "pkgbuild" to shell,
        ".bashrc" to shell,
        ".zshrc" to shell,
        ".profile" to shell,
        ".vimrc" to vim,
        ".env" to ini,
        ".npmrc" to ini,
        ".prettierrc" to json,
        ".babelrc" to json
    )

    fun detect(path: String, content: String? = null): LanguageSpec {
        val name = path.substringAfterLast('/').lowercase()
        byFileName[name]?.let { return it }
        val ext = name.substringAfterLast('.', "")

        // .m 既可能是 Objective-C 也可能是 MATLAB，按内容嗅探
        if (ext == "m") {
            val sample = content?.take(4096).orEmpty()
            val looksObjc = sample.contains("@interface") || sample.contains("@implementation") ||
                sample.contains("#import") || sample.contains("@property")
            return if (looksObjc) objc else matlab
        }

        // .v 既是 Verilog 也是 V 语言，按内容嗅探
        if (ext == "v") {
            val sample = content?.take(4096).orEmpty()
            val looksVerilog = sample.contains("module ") || sample.contains("endmodule")
            return if (looksVerilog) verilog else vlang
        }

        if (name.endsWith(".blade.php")) return blade

        if (ext.isNotEmpty()) {
            byExtension[ext]?.let { return it }
            // 没收录的扩展名也给基础着色，不让编辑器看起来是「没高亮」
            return generic
        }
        return plain
    }

    /** 给编辑器状态栏展示用 */
    fun displayName(path: String): String = detect(path).displayName

    val supportedExtensions: List<String>
        get() = all.flatMap { it.extensions }.distinct().sorted()
}