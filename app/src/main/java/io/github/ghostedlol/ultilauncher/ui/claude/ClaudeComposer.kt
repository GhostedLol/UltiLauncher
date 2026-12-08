package io.github.ghostedlol.ultilauncher.ui.claude

/**
 * JavaScript injected into claude.ai to fill the chat composer and send, because claude.ai
 * ignores `?q=`. Everything here is pure so the escaping can be unit-tested.
 */
object ClaudeComposer {

    /** Composer selectors, most specific first. */
    private val SELECTORS = listOf(
        "div.ProseMirror[contenteditable=true]",
        "div[contenteditable=\"true\"]",
        "[data-testid=\"chat-input\"]",
        "textarea",
    )

    const val READY = "ready"
    const val WAIT = "wait"
    const val LOGIN = "login"
    const val FILLED = "filled"
    const val CLICKED = "clicked"
    const val ENTER = "enter"

    /** Quotes [text] as a JavaScript string literal that is also safe inside HTML. */
    fun jsString(text: String): String = buildString(text.length + 2) {
        append('"')
        for (c in text) {
            when {
                c == '\\' -> append("\\\\")
                c == '"' -> append("\\\"")
                c == '\n' -> append("\\n")
                c == '\r' -> append("\\r")
                c == '\t' -> append("\\t")
                c < ' ' || c == '\u007f' || c == '\u2028' || c == '\u2029' || c == '<' || c == '>' || c == '&' ->
                    append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> append(c)
            }
        }
        append('"')
    }

    private val FIND: String =
        "function find(){var s=" + SELECTORS.joinToString(",", "[", "]") { jsString(it) } +
            ";for(var i=0;i<s.length;i++){var e=document.querySelector(s[i]);if(e)return e;}return null;}"

    /** Returns "ready" when the composer exists, "login" on a sign-in page, else "wait". */
    fun probeScript(): String =
        "(function(){" + FIND +
            "if(find())return \"$READY\";" +
            "if(/^\\/(login|logout|sign|auth)/.test(location.pathname)||document.querySelector('input[type=\"email\"]'))return \"$LOGIN\";" +
            "return \"$WAIT\";})()"

    /** Focuses the composer and inserts [text]. Returns "filled", "no-composer" or "insert-failed". */
    fun fillScript(text: String): String =
        "(function(text){" + FIND +
            "var el=find();if(!el)return \"no-composer\";el.focus();" +
            "if(el.tagName===\"TEXTAREA\"||el.tagName===\"INPUT\"){" +
            "var proto=el.tagName===\"TEXTAREA\"?HTMLTextAreaElement.prototype:HTMLInputElement.prototype;" +
            "Object.getOwnPropertyDescriptor(proto,\"value\").set.call(el,text);" +
            "el.dispatchEvent(new Event(\"input\",{bubbles:true}));return \"$FILLED\";}" +
            "document.execCommand(\"selectAll\",false,null);" +
            "var ok=document.execCommand(\"insertText\",false,text);" +
            "if(!ok){el.dispatchEvent(new InputEvent(\"beforeinput\",{inputType:\"insertText\",data:text,bubbles:true,cancelable:true}));" +
            "el.textContent=text;el.dispatchEvent(new InputEvent(\"input\",{inputType:\"insertText\",data:text,bubbles:true}));}" +
            "return (el.innerText||el.value||\"\").length>0?\"$FILLED\":\"insert-failed\";" +
            "})(${jsString(text)})"

    /** Clicks the send button, or presses Enter in the composer. Returns "clicked", "enter" or "no-composer". */
    fun submitScript(): String =
        "(function(){" + FIND +
            "var b=document.querySelector('button[aria-label=\"Send message\"]')||document.querySelector('button[aria-label*=\"Send\"]');" +
            "if(b&&!b.disabled){b.click();return \"$CLICKED\";}" +
            "var el=find();if(!el)return \"no-composer\";el.focus();" +
            "var o={key:\"Enter\",code:\"Enter\",keyCode:13,which:13,bubbles:true,cancelable:true};" +
            "el.dispatchEvent(new KeyboardEvent(\"keydown\",o));el.dispatchEvent(new KeyboardEvent(\"keyup\",o));return \"$ENTER\";})()"

    /** evaluateJavascript returns JSON; a string result comes back quoted. */
    fun parseResult(raw: String?): String = raw.orEmpty().trim().removeSurrounding("\"")
}
