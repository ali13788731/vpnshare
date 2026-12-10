const {JSDOM}=require("jsdom");const fs=require("fs");
let html=fs.readFileSync("/home/claude/proj/vpnshare-main/windows/ui/index.html","utf8").replace('<script src="/jsQR.js"></script>','').replace("__TOKEN__","tok");
const errs=[];let es;
const dom=new JSDOM(html,{runScripts:"dangerously",pretendToBeVisual:true,url:"http://127.0.0.1:47480/",beforeParse(w){
 w.EventSource=function(){es=this;};w.fetch=async()=>({ok:true,json:async()=>({ok:true,exitIp:"1.2.3.4",country:"NL",pingMs:80,mbps:42}),blob:async()=>new Blob(["x"])});
 w.matchMedia=()=>({matches:false});w.HTMLCanvasElement.prototype.getContext=()=>new Proxy({}, {get:()=>()=>{},set:()=>true});
 w.addEventListener("error",e=>errs.push(e.message));}});
const w=dom.window;const base={settings:{lang:"fa",theme:"system",setProxy:true,localPort:18080,tutorialSeen:true,autoReconnect:true},hasLast:true,lastName:"Ali",version:"3.0.0",nets:1};
const push=s=>es.onmessage({data:JSON.stringify({...base,state:s})});
const text=()=>w.document.querySelector("#v-home").textContent.replace(/\s+/g," ").trim();
const st={proxySet:true,up:0,down:0,latencyMs:0,denied:0};
push({s:"idle",...st});console.log("idle:",text().slice(0,60));
w.eval("mode=\"code\";homeKey=\"\";render()");console.log("code tab has input:",!!w.document.querySelector("#code"));
push({s:"connecting",stage:"FIND",...st});console.log("connecting:",text().slice(0,50));
push({s:"connected",host:"Ali",hostIp:"192.168.43.x",since:Math.floor(Date.now()/1000)-65,port:18080,...st,up:5000,down:90000,latencyMs:35});console.log("connected:",text().slice(0,80));
push({s:"connected",host:"Ali",hostIp:"192.168.43.x",since:Math.floor(Date.now()/1000)-66,port:18080,...st,up:9000,down:290000,latencyMs:35});
push({s:"reconnecting",attempt:2,host:"Ali",...st,latencyMs:0});console.log("reconnecting:",text().slice(0,70));
push({s:"failed",error:"WRONG_CODE",...st});console.log("failed:",text().slice(0,90));
for(const t of["guide","set","home"]){w.go(t);}
w.go("guide");w.eval("window._q=\"dns\";renderGuide()");console.log("guide search 'dns' sections:",w.document.querySelectorAll("#v-guide details").length);
w.eval("cfg.lang=\"en\";go(\"set\")");console.log("settings en:",w.document.querySelector("#v-set h2").textContent);
console.log(errs.length?("ERRORS: "+errs.join("|")):"NO RUNTIME ERRORS");
process.exit(0);
