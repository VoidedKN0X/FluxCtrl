// Evaluates a JavaScript expression in a debug build's WebView (the call page) over the DevTools protocol, for the
// emulator call test: node tools/cdp.mjs <port> '<expression>'  (after adb forward tcp:<port> localabstract:webview_devtools_remote_<pid>).
const [port, expr] = process.argv.slice(2);
const pages = await (await fetch(`http://127.0.0.1:${port}/json`)).json();
const page = pages.find((p) => p.url.includes('appassets.androidplatform.net/call')) || pages[0];
const ws = new WebSocket(page.webSocketDebuggerUrl);
ws.onopen = () => ws.send(JSON.stringify({ id: 1, method: 'Runtime.evaluate', params: { expression: expr, awaitPromise: true, returnByValue: true } }));
ws.onmessage = (m) => { const v = JSON.parse(m.data); if (v.id === 1) { console.log(JSON.stringify(v.result?.result?.value ?? v.result)); ws.close(); } };
setTimeout(() => { console.log('timeout'); process.exit(1); }, 8000);
