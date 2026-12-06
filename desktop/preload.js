'use strict';
const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('hs', {
  call: (cmd, arg) => ipcRenderer.invoke('hs', cmd, arg),
  onState: (fn) => { const h = (_e, s) => fn(s); ipcRenderer.on('state', h); return () => ipcRenderer.removeListener('state', h); },
  onEvent: (fn) => { const h = (_e, ev) => fn(ev); ipcRenderer.on('event', h); return () => ipcRenderer.removeListener('event', h); }
});
