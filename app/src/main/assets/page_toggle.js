(function(){ var v=document.querySelector('video'); if(!v) return 'novideo'; if(v.paused){ v.muted=false; v.play(); return 'play'; } v.pause(); return 'pause'; })()
