(function(){ var v=document.querySelector('video'); if(!v) return 'novideo'; v.muted=false; if(v.volume===0) v.volume=1; return v.muted?'muted':'unmuted'; })()
