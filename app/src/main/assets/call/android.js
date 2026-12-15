// SPDX-License-Identifier: GPL-3.0-only
// FluxCtrl for Android: the call page (call.js, the same as FluxCtrl for Linux's call window) talks to its window
// through window.webkit.messageHandlers.flux; on Android the window is a web view with the fluxAndroid bridge.
'use strict';
window.webkit = { messageHandlers: { flux: { postMessage: (s) => { try { window.fluxAndroid.postMessage(String(s)); } catch (e) {} } } } };
