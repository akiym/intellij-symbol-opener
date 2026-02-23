# Symbol Opener for JetBrains IDEs

IntelliJ plugin that opens symbol definitions via `jetbrains://` protocol handler. Ported from [symbol-opener](https://github.com/mash/symbol-opener) (VS Code/Cursor extension).

## URI Format

### Symbol

```
jetbrains://idea/com.github.akiym.symbol-opener?symbol=createHandler&cwd=/path/to/project&kind=Function
```

| Parameter | Required | Description                                    |
| --------- | -------- | ---------------------------------------------- |
| `symbol`  | Yes      | Symbol name to search                          |
| `cwd`     | Yes      | Project root directory                         |
| `kind`    | No       | Filter by kind (Function, Class, Method, etc.) |

### File

```
jetbrains://idea/com.github.akiym.symbol-opener?file=src/main/App.kt&cwd=/path/to/project&line=42&endLine=50&column=10
```

| Parameter | Required | Description                                       |
| --------- | -------- |---------------------------------------------------|
| `file`    | Yes      | File path to open                                 |
| `cwd`     | Yes      | Project root directory                            |
| `line`    | No       | Line number to navigate to (1-based)              |
| `endLine` | No       | End line for range selection (1-based)            |
| `column`  | No       | Column number to navigate to (1-based, default 1) |

### File Path Resolution

The `file` parameter is resolved in the following order:

1. **Absolute path** — opened directly
2. **Relative path** — resolved against `cwd`
3. **Partial path** — searches the project for files whose path ends with the given value (e.g., `App.kt` or `main/App.kt`)

If multiple files match a partial path, a popup is shown to choose from the candidates.

## Usage

```bash
# Open by symbol
open "jetbrains://idea/com.github.akiym.symbol-opener?symbol=createHandler&cwd=/Users/you/src/your-project"

# Open by file
open "jetbrains://idea/com.github.akiym.symbol-opener?file=src/main/App.kt&cwd=/Users/you/src/your-project"

# Open file at specific line and column
open "jetbrains://idea/com.github.akiym.symbol-opener?file=src/main/App.kt&cwd=/Users/you/src/your-project&line=42&column=10"

# Open file with line range selection
open "jetbrains://idea/com.github.akiym.symbol-opener?file=src/main/App.kt&cwd=/Users/you/src/your-project&line=42&endLine=50"
```

> **Note**: The `jetbrains://` protocol is handled by JetBrains Toolbox. Make sure Toolbox is installed and running.

## How It Works

1. **URI Handling** — Receives the `jetbrains://idea/com.github.akiym.symbol-opener?...` URI via `JBProtocolCommand`.
2. **Project Resolution** — Finds the open project matching `cwd`, or opens the directory as a new project.
3. **Indexing** — Waits for IntelliJ's indexing to complete (`DumbService.runWhenSmart`), replacing the LSP retry loop used in the VS Code version.
4. **Symbol Search** — Queries IntelliJ's symbol index (`GotoSymbolModel2`) for exact name matches, optionally filtered by `kind`.
5. **Navigation** — Opens the file and navigates to the symbol definition.

## Differences from VS Code Version

| Aspect | VS Code | IntelliJ |
| --- | --- | --- |
| Protocol | `cursor://maaashjp.symbol-opener` | `jetbrains://idea/com.github.akiym.symbol-opener` |
| Symbol search | LSP workspace symbol provider | IntelliJ's built-in symbol index |
| Index readiness | Retry loop with configurable count/interval | `DumbService.runWhenSmart` |
| LSP activation | Opens source file to trigger LSP startup | Not needed (IntelliJ indexes automatically) |

## Build

```bash
./gradlew buildPlugin
```

The plugin ZIP will be generated in `build/distributions/`.

## Install from Disk

1. Build the plugin with the command above.
2. In your JetBrains IDE, go to **Settings → Plugins → ⚙️ → Install Plugin from Disk...**
3. Select the ZIP file from `build/distributions/`.

## Credits

- Original VS Code extension: [mash/symbol-opener](https://github.com/mash/symbol-opener)
