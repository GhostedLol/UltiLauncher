package io.github.ghostedlol.ultilauncher.browser.passwords

/** Builds the JavaScript that fills a login form. Values are embedded only as escaped string literals. */
object FillScript {
    /** JS string literal with quotes, safe against script/HTML breakouts and line separators. */
    fun literal(s: String): String = buildString {
        append('"')
        for (c in s) {
            when {
                c == '"' -> append("\\\"")
                c == '\\' -> append("\\\\")
                c == '\n' -> append("\\n")
                c == '\r' -> append("\\r")
                c == '\t' -> append("\\t")
                c.code < 0x20 || c == '<' || c == '>' || c == '&' || c == ' ' || c == ' ' || c == '\u007f' ->
                    append("\\u").append(c.code.toString(16).padStart(4, '0'))
                else -> append(c)
            }
        }
        append('"')
    }

    fun build(username: String, password: String): String =
        "(function(u,p){$BODY})(${literal(username)},${literal(password)});"

    private val BODY = """
var vis=function(e){if(!e||e.disabled||e.readOnly)return false;var r=e.getBoundingClientRect();var s=getComputedStyle(e);return r.width>0&&r.height>0&&s.visibility!=='hidden'&&s.display!=='none';};
var set=function(e,v){var d=Object.getOwnPropertyDescriptor(Object.getPrototypeOf(e),'value');if(d&&d.set){d.set.call(e,v);}else{e.value=v;}e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));};
var pw=Array.prototype.filter.call(document.querySelectorAll('input[type=password]'),vis)[0];
var all=Array.prototype.filter.call(document.querySelectorAll('input'),function(e){var t=(e.type||'text').toLowerCase();return vis(e)&&(t==='text'||t==='email'||t==='tel');});
var user=null;
if(pw){for(var i=0;i<all.length;i++){if(all[i].compareDocumentPosition(pw)&Node.DOCUMENT_POSITION_FOLLOWING){user=all[i];}}}
else{user=all.filter(function(e){var a=(e.autocomplete||'').toLowerCase();return a.indexOf('username')>=0||e.type==='email';})[0]||null;}
if(user&&u){set(user,u);}
if(pw){set(pw,p);}
return (user?'u':'')+(pw?'p':'');
""".trimIndent().replace("\n", "")
}
