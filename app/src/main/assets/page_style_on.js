(function(){
  var v=document.querySelector('video');
  if(!v) return 'novideo';
  var root=document.documentElement;
  if(document.querySelector('[role="dialog"],[role="alertdialog"]')||v.error){ root.classList.remove('fbp'); return 'gate'; }
  var old=document.querySelectorAll('video.fbp-v');
  for(var i=0;i<old.length;i++){ if(old[i]!==v) old[i].classList.remove('fbp-v'); }
  v.classList.add('fbp-v');
  var o2=document.querySelectorAll('.fbp-a'); for(var j=0;j<o2.length;j++) o2[j].classList.remove('fbp-a');
  for(var p=v.parentElement;p&&p!==root;p=p.parentElement) p.classList.add('fbp-a');
  if(!document.getElementById('fbp-style')){
    var s=document.createElement('style'); s.id='fbp-style';
    s.textContent='html.fbp,html.fbp body{background:#000!important;overflow:hidden!important}'
      +'html.fbp *{visibility:hidden!important}'
      +'html.fbp .fbp-a{transform:none!important;filter:none!important;perspective:none!important;contain:none!important;will-change:auto!important;overflow:visible!important;clip-path:none!important}'
      +'html.fbp video.fbp-v{visibility:visible!important;position:fixed!important;top:0!important;left:0!important;'
      +'width:100vw!important;height:100vh!important;max-width:none!important;max-height:none!important;'
      +'object-fit:contain!important;background:#000!important;z-index:2147483647!important;transform:none!important}';
    (document.head||root).appendChild(s);
  }
  root.classList.add('fbp');
  return 'ok';
})()
