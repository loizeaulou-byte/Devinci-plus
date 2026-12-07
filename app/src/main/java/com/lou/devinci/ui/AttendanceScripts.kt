package com.lou.devinci.ui

import org.json.JSONObject

/** Scripts lus/joués sur la page des présences de l'école, partagés par l'appel en arrière-plan et la page visible. */
object AttendanceScripts {
    /** evaluateJavascript renvoie une chaîne JSON ("..." ou null). */
    fun decode(raw: String?): String? =
        if (raw == null || raw == "null") null else runCatching { JSONObject("{\"v\":$raw}").optString("v") }.getOrNull()

    fun findCourseJs(start: String, title: String): String {
        val s = JSONObject.quote(start)
        val t = JSONObject.quote(title)
        return """
            (function(){
              function norm(x){return (x||'').normalize('NFD').replace(/[̀-ͯ]/g,'').toLowerCase();}
              var start=$s, title=norm($t), best=null, bestScore=0;
              var links=[].slice.call(document.querySelectorAll('a[href*="/student/presences/"]'));
              links.forEach(function(a){
                if(!/\/student\/presences\/\d+/.test(a.getAttribute('href')||'')) return;
                var row=a.closest('tr,li,.card,.row,div')||a; var txt=norm(row.innerText)+' '+norm(a.innerText);
                var score=0; if(start && txt.indexOf(start)>=0) score+=2;
                title.split(/\s+/).forEach(function(w){ if(w.length>3 && txt.indexOf(w)>=0) score+=1; });
                if(score>bestScore){bestScore=score;best=a.href;}
              });
              return bestScore>=2 ? best : null;
            })();
        """.trimIndent()
    }

    /** Bouton de validation de l'école : un seul appui, sur un élément visible et actif. Sinon renvoie le texte de la page. */
    val CLICK_JS = """
        (function(){
          var re=/(valider|je suis pr[eé]sent|signer|confirmer ma pr[eé]sence|marquer.*pr[eé]sent)/i;
          var els=[].slice.call(document.querySelectorAll('button, input[type=submit], input[type=button], a.btn, a.button, [role=button]'));
          for(var i=0;i<els.length;i++){
            var e=els[i]; var label=(e.innerText||e.value||e.getAttribute('aria-label')||'');
            if(!re.test(label)) continue;
            if(e.disabled || e.getAttribute('aria-disabled')==='true' || e.offsetParent===null) continue;
            e.click(); return 'clicked';
          }
          return 'text:'+(document.body?document.body.innerText:'').slice(0,3000);
        })();
    """.trimIndent()
}
