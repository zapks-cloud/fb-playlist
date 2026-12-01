(function(){try{
 var v=document.querySelector('video');
 if(!window.__fbctl){window.__fbctl=1;
  var st=document.createElement('style');
  st.textContent='.ytp-chrome-top,.ytp-pause-overlay,.ytp-ce-element,.ytp-endscreen-content,.ytp-watermark,.ytp-gradient-top,.ytp-show-cards-title,.ytp-chrome-bottom{display:none!important}';
  document.head.appendChild(st);
  var g=function(){return document.querySelector('video');};
  window.ctl={
   play:function(){var x=g();if(x)x.play();},
   pause:function(){var x=g();if(x)x.pause();},
   unmute:function(){var x=g();if(x)x.muted=false;},
   seekBy:function(ms){var x=g();if(!x)return;var t=x.currentTime+(Number(ms)||0)/1000;if(t<0)t=0;if(x.duration>0&&t>x.duration-0.5)t=x.duration-0.5;x.currentTime=t;}
  };
  if(v){try{v.muted=false;v.play();}catch(e){}}
 }
 var e=document.querySelector('.ytp-error');
 var bt=(document.body&&document.body.innerText||'');
 var r={v:v?1:0,err:/confirm you.{1,3}re not a bot/i.test(bt)?'bot':(e?(e.innerText||'x').substring(0,80):'')};
 if(v){r.pos=v.currentTime;r.dur=isFinite(v.duration)?v.duration:0;r.paused=v.paused;r.ended=v.ended;}
 return JSON.stringify(r);
}catch(x){return JSON.stringify({x:String(x)});}})()
