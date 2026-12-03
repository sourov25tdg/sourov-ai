package com.example.studio

import com.example.ai.JsonCodec

object ProjectScaffolds {
    fun defaultFilesFor(
        projectName: String,
        framework: ProjectFramework,
        port: Int,
        bindHost: String = "127.0.0.1",
    ): Map<String, String> {
        val safeHost = if (bindHost.trim() == "0.0.0.0") "0.0.0.0" else "127.0.0.1"
        return when (framework) {
            ProjectFramework.PYTHON -> mapOf(
                "app.py" to """
                    from http.server import BaseHTTPRequestHandler, HTTPServer
                    import json
                    import os

                    HOST = os.environ.get("SERVER_HOST", "$safeHost")
                    PORT = int(os.environ.get("SERVER_PORT", "$port"))


                    class Handler(BaseHTTPRequestHandler):
                        def _send_json(self, status_code: int, payload: dict):
                            body = json.dumps(payload).encode("utf-8")
                            self.send_response(status_code)
                            self.send_header("Content-Type", "application/json; charset=utf-8")
                            self.send_header("Content-Length", str(len(body)))
                            self.end_headers()
                            self.wfile.write(body)

                        def do_GET(self):
                            if self.path == "/health":
                                self._send_json(200, {"status": "ok", "project": "$projectName"})
                            elif self.path == "/api/info":
                                self._send_json(200, {"service": "$projectName", "runtime": "python-stdlib"})
                            else:
                                self._send_json(404, {"error": "Not found"})


                    if __name__ == "__main__":
                        print(f"Starting $projectName on http://{HOST}:{PORT}")
                        HTTPServer((HOST, PORT), Handler).serve_forever()
                """.trimIndent(),
                "README.md" to "# $projectName\n\nRun locally:\n```bash\npython app.py\n```\n",
            )

            ProjectFramework.FLASK -> mapOf(
                "app.py" to """
                    import os
                    from flask import Flask, jsonify
                    from routes.api import api_bp

                    app = Flask(__name__)
                    app.register_blueprint(api_bp, url_prefix="/api")


                    @app.get("/health")
                    def health():
                        return jsonify({"status": "ok", "framework": "flask", "project": "$projectName"})


                    if __name__ == "__main__":
                        host = os.environ.get("FLASK_HOST", "$safeHost")
                        port = int(os.environ.get("FLASK_PORT", "$port"))
                        app.run(host=host, port=port, debug=False)
                """.trimIndent(),
                "routes/api.py" to """
                    from flask import Blueprint, jsonify, request

                    api_bp = Blueprint("api", __name__)


                    @api_bp.get("/status")
                    def status():
                        return jsonify({"status": "running", "endpoints": ["/health", "/api/status", "/api/echo"]})


                    @api_bp.post("/echo")
                    def echo():
                        data = request.get_json(silent=True) or {}
                        message = str(data.get("message", "")).strip()
                        if not message:
                            return jsonify({"error": "message is required"}), 400
                        return jsonify({"received": message})
                """.trimIndent(),
                "requirements.txt" to "flask>=3.0.0\n",
                "README.md" to "# $projectName (Flask)\n\n```bash\npip install -r requirements.txt\npython app.py\n```\n",
            )

            ProjectFramework.FASTAPI -> mapOf(
                "main.py" to """
                    import os
                    import uvicorn
                    from fastapi import FastAPI
                    from schemas import ItemPayload

                    app = FastAPI(title="$projectName")


                    @app.get("/health")
                    def health():
                        return {"status": "ok", "framework": "fastapi", "project": "$projectName"}


                    @app.get("/api/items")
                    def list_items():
                        return {"items": [{"id": 1, "name": "Sample Resource"}]}


                    @app.post("/api/items")
                    def create_item(payload: ItemPayload):
                        return {"created": True, "item": payload.model_dump()}


                    if __name__ == "__main__":
                        host = os.environ.get("UVICORN_HOST", "$safeHost")
                        port = int(os.environ.get("UVICORN_PORT", "$port"))
                        uvicorn.run(app, host=host, port=port)
                """.trimIndent(),
                "schemas.py" to """
                    from pydantic import BaseModel, Field


                    class ItemPayload(BaseModel):
                        name: str = Field(min_length=1, max_length=120)
                        description: str = Field(default="", max_length=500)
                """.trimIndent(),
                "requirements.txt" to "fastapi>=0.115.0\nuvicorn>=0.30.0\npydantic>=2.7.0\n",
                "README.md" to "# $projectName (FastAPI)\n\n```bash\npip install -r requirements.txt\npython main.py\n```\n",
            )

            ProjectFramework.WEB -> mapOf(
                "index.html" to """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>$projectName</title>
                      <link rel="stylesheet" href="styles.css" />
                    </head>
                    <body>
                      <main class="glass-card">
                        <h1>$projectName</h1>
                        <p id="status">Interactive Web App generated in DK JARVIS AI.</p>
                        <button id="actionBtn" type="button">Test Interaction</button>
                      </main>
                      <script src="app.js"></script>
                    </body>
                    </html>
                """.trimIndent(),
                "styles.css" to """
                    body {
                      margin: 0;
                      min-height: 100vh;
                      display: grid;
                      place-items: center;
                      font-family: system-ui, sans-serif;
                      background: linear-gradient(135deg, #060b14, #0f2544);
                      color: #f1f5f9;
                    }
                    .glass-card {
                      padding: 2rem;
                      border-radius: 20px;
                      background: rgba(255, 255, 255, 0.08);
                      border: 1px solid rgba(34, 211, 238, 0.35);
                      backdrop-filter: blur(14px);
                    }
                    button {
                      padding: 0.7rem 1.2rem;
                      border: none;
                      border-radius: 12px;
                      background: #22d3ee;
                      color: #04141d;
                      font-weight: 600;
                      cursor: pointer;
                    }
                """.trimIndent(),
                "app.js" to """
                    document.getElementById("actionBtn")?.addEventListener("click", () => {
                      const statusEl = document.getElementById("status");
                      if (statusEl) {
                        statusEl.textContent = "Button clicked at " + new Date().toLocaleTimeString();
                      }
                    });
                """.trimIndent(),
            )

            ProjectFramework.KOTLIN -> mapOf(
                "Main.kt" to """
                    data class ServiceStatus(val name: String, val healthy: Boolean)

                    fun main() {
                        val status = ServiceStatus(name = "$projectName", healthy = true)
                        println("Service=${'$'}{status.name} healthy=${'$'}{status.healthy}")
                    }
                """.trimIndent(),
            )

            ProjectFramework.GENERAL -> mapOf(
                "main.py" to """
                    def main():
                        print("DK JARVIS AI Workspace: $projectName")


                    if __name__ == "__main__":
                        main()
                """.trimIndent(),
                "README.md" to "# $projectName\n\nGenerated in DK JARVIS AI Developer Studio.\n",
            )
        }
    }
}

data class ParsedStudioOutput(
    val explanation: String,
    val files: List<PendingFileChange>,
    val hasExternalExposeWarning: Boolean,
)

object ProjectArtifactParser {
    private val explicitFileRegex = Regex(
        """<<<FILE:\s*([^\n>]+?)>>>\s*\r?\n(.*?)\r?\n<<<END_FILE>>>""",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )

    private val fencedBlockRegex = Regex(
        """```([a-zA-Z0-9_+-]*)[ \t]*([^\n]*)\r?\n(.*?)```""",
        setOf(RegexOption.DOT_MATCHES_ALL),
    )

    fun buildPrompt(
        taskType: AiTaskType,
        userPrompt: String,
        project: WorkspaceProject?,
        activeFilePath: String?,
        activeFileContent: String?,
    ): String {
        val contextHeader = buildString {
            appendLine("You are DK JARVIS AI Developer Assistant.")
            appendLine("Task Type: ${taskType.labelEn}")
            if (project != null) {
                appendLine("Target Project: ${project.name} (${project.framework.displayName})")
            }
            if (!activeFilePath.isNullOrBlank() && !activeFileContent.isNullOrBlank()) {
                appendLine("Currently open file ($activeFilePath):")
                appendLine("```")
                appendLine(activeFileContent.take(4000))
                appendLine("```")
            }
            if (taskType != AiTaskType.EXPLAIN_CODE) {
                appendLine(
                    """
                    When outputting source files to create or update, format each file strictly using:
                    <<<FILE: relative/path/to/file.ext>>>
                    <complete file contents>
                    <<<END_FILE>>>
                    Include a short plain-text explanation before or after the file blocks. Bind servers to 127.0.0.1 by default and never hardcode API keys or secrets.
                    """.trimIndent(),
                )
            }
        }
        return "$contextHeader\n\nUser Request:\n$userPrompt"
    }

    fun parseAiOutput(
        rawReply: String,
        existingFiles: Map<String, String> = emptyMap(),
        fallbackFileName: String = "generated_code.py",
    ): ParsedStudioOutput {
        val changes = mutableListOf<PendingFileChange>()
        val explicitMatches = explicitFileRegex.findAll(rawReply).toList()

        if (explicitMatches.isNotEmpty()) {
            explicitMatches.forEach { match ->
                val rawPath = sanitizeRelativePath(match.groupValues[1])
                val code = match.groupValues[2].trimEnd()
                if (rawPath.isNotEmpty() && code.isNotEmpty()) {
                    val orig = existingFiles[rawPath]
                    changes += PendingFileChange(
                        relativePath = rawPath,
                        content = code,
                        isNewFile = orig == null,
                        originalContent = orig,
                    )
                }
            }
            val cleanedExplanation = explicitFileRegex.replace(rawReply, "").trim()
                .ifEmpty { "Generated ${changes.size} file(s) ready for review." }
            return buildResult(cleanedExplanation, changes)
        }

        // Check JSON {"files":[{"path":..., "content":...}]} envelope
        val trimmed = rawReply.trim()
        if (trimmed.startsWith("{") && trimmed.contains("\"files\"")) {
            val jsonParsed = runCatching { JsonCodec.parseObject(trimmed) }.getOrNull()
            val filesList = jsonParsed?.get("files") as? List<*>
            if (!filesList.isNullOrEmpty()) {
                filesList.forEach { item ->
                    val map = item as? Map<*, *> ?: return@forEach
                    val path = sanitizeRelativePath((map["path"] ?: map["file"]) as? String ?: "")
                    val content = (map["content"] as? String).orEmpty()
                    if (path.isNotEmpty() && content.isNotBlank()) {
                        val orig = existingFiles[path]
                        changes += PendingFileChange(
                            relativePath = path,
                            content = content,
                            isNewFile = orig == null,
                            originalContent = orig,
                        )
                    }
                }
                if (changes.isNotEmpty()) {
                    val expl = (jsonParsed["explanation"] as? String)?.takeIf { it.isNotBlank() }
                        ?: "Generated ${changes.size} file(s) ready for review."
                    return buildResult(expl, changes)
                }
            }
        }

        // Fallback: extract standard fenced markdown code blocks
        val fencedMatches = fencedBlockRegex.findAll(rawReply).toList()
        if (fencedMatches.isNotEmpty()) {
            fencedMatches.forEachIndexed { idx, match ->
                val lang = match.groupValues[1].lowercase()
                val headerMeta = match.groupValues[2].trim()
                val code = match.groupValues[3].trimEnd()
                if (code.isBlank()) return@forEachIndexed

                val extractedName = extractFilenameHint(headerMeta, code)
                val path = sanitizeRelativePath(
                    extractedName ?: inferDefaultFileName(lang, idx, fallbackFileName),
                )
                if (path.isNotEmpty()) {
                    val orig = existingFiles[path]
                    changes += PendingFileChange(
                        relativePath = path,
                        content = code,
                        isNewFile = orig == null,
                        originalContent = orig,
                    )
                }
            }
            val explanation = fencedBlockRegex.replace(rawReply, "").trim()
                .ifEmpty { "Generated ${changes.size} code file(s) ready for review." }
            return buildResult(explanation, changes)
        }

        return ParsedStudioOutput(
            explanation = rawReply.trim(),
            files = emptyList(),
            hasExternalExposeWarning = rawReply.contains("0.0.0.0"),
        )
    }

    private fun buildResult(
        explanation: String,
        changes: List<PendingFileChange>,
    ): ParsedStudioOutput {
        val exposesNetwork = changes.any { it.content.contains("0.0.0.0") }
        return ParsedStudioOutput(
            explanation = explanation,
            files = changes,
            hasExternalExposeWarning = exposesNetwork,
        )
    }

    private fun extractFilenameHint(meta: String, code: String): String? {
        val metaMatch = Regex("""(?:file|path|filename)\s*[:=]\s*([^\s]+)""", RegexOption.IGNORE_CASE)
            .find(meta)
        if (metaMatch != null) return metaMatch.groupValues[1]

        val firstLine = code.lineSequence().firstOrNull().orEmpty().trim()
        val commentMatch = Regex("""^(?:#|//|<!--)\s*(?:file|filename|path)\s*[:=]\s*([^\s>]+)""", RegexOption.IGNORE_CASE)
            .find(firstLine)
        return commentMatch?.groupValues?.get(1)
    }

    private fun inferDefaultFileName(lang: String, index: Int, fallback: String): String {
        val suffix = if (index == 0) "" else "_${index + 1}"
        return when (lang) {
            "python", "py" -> "app$suffix.py"
            "html" -> if (index == 0) "index.html" else "page$suffix.html"
            "css" -> if (index == 0) "styles.css" else "styles$suffix.css"
            "javascript", "js" -> if (index == 0) "app.js" else "script$suffix.js"
            "kotlin", "kt" -> if (index == 0) "Main.kt" else "File$suffix.kt"
            "json" -> "config$suffix.json"
            else -> if (index == 0) fallback else "${fallback.substringBeforeLast('.')}$suffix.${fallback.substringAfterLast('.', "txt")}"
        }
    }

    private fun sanitizeRelativePath(raw: String): String {
        val cleaned = raw.trim().replace('\\', '/').trim('"', '\'', '`').trimStart('/')
        val segments = cleaned.split('/').filter { it.isNotBlank() && it != "." && it != ".." }
        return segments.joinToString("/")
    }
}
