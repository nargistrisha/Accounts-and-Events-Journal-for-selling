const { contextBridge, ipcRenderer } = require('electron');

// Exposes Windows Hello (PIN / fingerprint / face) to the app's lock screen.
contextBridge.exposeInMainWorld('NativeAuth', {
  label: 'Windows PIN',
  // Resolves true when verified, otherwise a short message ('' if cancelled).
  verify: () => ipcRenderer.invoke('auth:verify'),
  // Called when Windows itself is locked, so the app locks too.
  onLock: (cb) => ipcRenderer.on('app:lock', () => cb())
});

// Lets Settings > App icon change the window and taskbar icon.
contextBridge.exposeInMainWorld('WinIcon', {
  get: () => ipcRenderer.sendSync('icon:get'),
  set: (v) => ipcRenderer.invoke('icon:set', v)
});

// Google sign-in for the hidden Drive backup folder (the work happens in main.js).
contextBridge.exposeInMainWorld('WinGoogle', {
  state: () => ipcRenderer.invoke('ga:state'),
  signIn: () => ipcRenderer.invoke('ga:signin'),
  token: (force) => ipcRenderer.invoke('ga:token', !!force),
  signOut: () => ipcRenderer.invoke('ga:signout')
});

// Device id used to tie the free trial and licence keys to this computer.
contextBridge.exposeInMainWorld('WinDevice', { id: () => ipcRenderer.invoke('dev:id') });

// Microsoft Store purchases. Only present in the Store version of the app.
if (ipcRenderer.sendSync('store:avail')) {
  contextBridge.exposeInMainWorld('WinStore', {
    state: () => ipcRenderer.invoke('store:state'),
    refresh: () => ipcRenderer.invoke('store:state'),
    buy: (id) => ipcRenderer.invoke('store:buy', id)
  });
}
