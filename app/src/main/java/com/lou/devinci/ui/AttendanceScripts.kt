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

    /**
     * Sur la feuille de présence d'un cours (panneau #body_presence ou #presence_cours) :
     * - "done" si l'école affiche déjà un message de succès ;
     * - "code" si elle demande un code ou un champ à remplir (toi seul peux le faire : la page s'affiche) ;
     * - "clicked" après UN appui sur son bouton de validation ;
     * - sinon "text:" + le texte du panneau (appel fermé, pas ouvert…).
     * Le bouton est reconnu à son texte, son id ou sa classe (le bouton de l'école n'a pas forcément « Valider » écrit
     * dessus), ou parce que c'est le seul bouton du panneau. Les « Êtes-vous sûr ? » de la page sont acceptés,
     * puisque c'est toi qui as demandé la validation.
     */
    val CLICK_JS = """
        (function(){
          var panel=document.querySelector('#body_presence')||document.querySelector('#presence_cours')||document.querySelector('#main')||document.body;
          if(!panel) return 'text:';
          var al=[].slice.call(panel.querySelectorAll('.alert')).pop();
          if(al && /success/.test(al.className)) return 'done';
          function vis(e){ if(e.disabled||e.hidden||e.getAttribute('aria-hidden')==='true') return false; var cs=getComputedStyle(e); if(cs.display==='none'||cs.visibility==='hidden') return false; var r=e.getBoundingClientRect(); return r.width>0&&r.height>0; }
          function external(e){ return e.tagName==='A' && /^https?:/i.test(e.getAttribute('href')||'') && e.host!==location.host; }
          var clicks=[].slice.call(panel.querySelectorAll('button, input[type=submit], input[type=button], a.btn, .btn, [role=button]')).filter(function(e){return vis(e)&&!external(e);});
          var named=clicks.filter(function(e){ return /valid|pr[eé]sen|signer|sign|confirm|je suis|check/i.test((e.innerText||e.value||'')+' '+(e.id||'')+' '+(typeof e.className==='string'?e.className:'')); });
          var btn=named.length>=1?named[0]:(clicks.length===1?clicks[0]:null);
          var fields=[].slice.call(panel.querySelectorAll('input:not([type]), input[type=text], input[type=number], input[type=tel], input[type=password], textarea')).filter(vis);
          if(btn && fields.length) return 'code';
          if(!btn) return 'text:'+(panel.innerText||'').slice(0,3000);
          window.confirm=function(){return true;};
          window.alert=function(m){ document.documentElement.setAttribute('data-devinci-said', String(m||'').slice(0,300)); };
          [].slice.call(panel.querySelectorAll('input[type=checkbox]')).filter(vis).forEach(function(c){ if(!c.checked) c.click(); });
          btn.click();
          return 'clicked';
        })();
    """.trimIndent()

    /**
     * Après l'appui : accepte au plus une fenêtre de confirmation de la page (Bootstrap, SweetAlert…),
     * puis lit la réponse : "ok:" + message de succès, "err:" + message d'erreur, sinon "text:" + texte de la page.
     */
    val RESULT_JS = """
        (function(){
          window.confirm=function(){return true;};
          function vis(e){ var r=e.getBoundingClientRect(); return r.width>0&&r.height>0&&getComputedStyle(e).visibility!=='hidden'; }
          var box=[].slice.call(document.querySelectorAll('.modal.in, .modal.show, .swal2-popup, .sweet-alert, .bootbox, [role=dialog], [role=alertdialog]')).filter(vis)[0];
          if(box && !box.getAttribute('data-devinci-ok')){
            var btns=[].slice.call(box.querySelectorAll('button, a.btn, input[type=submit], input[type=button]')).filter(vis);
            var yes=btns.filter(function(b){ return /swal2-confirm|confirm|btn-primary|btn-success/.test(b.className)&&!/cancel|dismiss/i.test(b.className); })[0]
              ||btns.filter(function(b){ return /^(oui|yes|ok|confirmer|valider)\b/i.test((b.innerText||b.value||'').trim()); })[0];
            if(yes){ box.setAttribute('data-devinci-ok','1'); yes.click(); return 'modal'; }
          }
          var panel=document.querySelector('#body_presence')||document.querySelector('#presence_cours')||document.querySelector('#main')||document.body;
          var al=panel?[].slice.call(panel.querySelectorAll('.alert')).pop():null;
          var msg=al?(al.innerText||'').replace(/\s+/g,' ').trim().slice(0,300):'';
          if(al && /success/.test(al.className)) return 'ok:'+msg;
          var said=document.documentElement.getAttribute('data-devinci-said')||'';
          if(al && /danger|warning|error/.test(al.className) && msg) return 'err:'+msg;
          if(said) return 'err:'+said;
          return 'text:'+((panel&&panel.innerText)||'').slice(0,3000);
        })();
    """.trimIndent()
}
