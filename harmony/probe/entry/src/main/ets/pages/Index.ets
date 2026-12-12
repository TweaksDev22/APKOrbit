// OrbitProbe: one screen of experiments that answer "how can a native HarmonyOS
// app reach APKOrbit inside DroiTong (卓易通)?". Every result is shown on screen
// and written to hilog with the tag OrbitProbe (hdc hilog | grep OrbitProbe).
import { bundleManager, common, OpenLinkOptions, Want, wantConstant } from '@kit.AbilityKit';
import { BusinessError, deviceInfo, pasteboard } from '@kit.BasicServicesKit';
import { fileIo, fileUri, picker } from '@kit.CoreFileKit';
import { systemShare } from '@kit.ShareKit';
import { uniformTypeDescriptor } from '@kit.ArkData';
import { connection, socket } from '@kit.NetworkKit';
import { hilog } from '@kit.PerformanceAnalysisKit';
import { util } from '@kit.ArkTS';

const TAG = 'OrbitProbe';
const PORT = 47124;
const APK_MIME = 'application/vnd.android.package-archive';

interface ProbeLink {
  title: string;
  url: string;
}

// Links the current APKOrbit already handles (see its AndroidManifest.xml),
// so these tests need no change to the Android app.
const LINKS: ProbeLink[] = [
  { title: 'apkorbit://collection', url: 'apkorbit://collection?name=OrbitProbe&apps=org.mozilla.firefox' },
  { title: 'market://details', url: 'market://details?id=org.mozilla.firefox' },
  { title: 'play.google.com', url: 'https://play.google.com/store/apps/details?id=org.mozilla.firefox' },
];

@Entry
@Component
struct Index {
  @State logs: string[] = [];
  @State apkPath: string = '';
  @State serverOn: boolean = false;
  private server: socket.TCPSocketServer | null = null;
  private ctx: common.UIAbilityContext = getContext(this) as common.UIAbilityContext;

  aboutToAppear(): void {
    this.logEnvironment();
  }

  // ---------- helpers ----------

  log(line: string): void {
    const d = new Date();
    const pad = (n: number): string => (n < 10 ? '0' : '') + n;
    hilog.info(0x0000, TAG, '%{public}s', line);
    this.logs = [`[${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}] ${line}`, ...this.logs];
  }

  errText(e: Object): string {
    const b = e as BusinessError;
    return `code=${b.code} ${b.message}`;
  }

  requireApk(): boolean {
    if (this.apkPath === '') {
      this.log('Pick an APK file first (section 2).');
      return false;
    }
    return true;
  }

  apkUtd(): string {
    let id: string = uniformTypeDescriptor.UniformDataType.FILE;
    try {
      id = uniformTypeDescriptor.getUniformDataTypeByFilenameExtension('.apk');
    } catch (e) {
      this.log(`UTD lookup failed, using general.file: ${this.errText(e)}`);
    }
    return id;
  }

  // ---------- 0. environment ----------

  logEnvironment(): void {
    this.log(`Device: ${deviceInfo.marketName} | ${deviceInfo.displayVersion} | API ${deviceInfo.sdkApiVersion}`);
    this.log(`UTD for .apk = ${this.apkUtd()}`);
    for (const l of LINKS) {
      try {
        this.log(`canOpenLink(${l.title}) = ${bundleManager.canOpenLink(l.url)}`);
      } catch (e) {
        this.log(`canOpenLink(${l.title}) failed: ${this.errText(e)}`);
      }
    }
    this.logAddresses();
  }

  logAddresses(): void {
    try {
      const props = connection.getConnectionPropertiesSync(connection.getDefaultNetSync());
      const addrs = props.linkAddresses.map((a: connection.LinkAddress) => a.address.address);
      this.log(`Device IPs: ${addrs.join(', ')}`);
    } catch (e) {
      this.log(`IP lookup failed: ${this.errText(e)}`);
    }
  }

  // ---------- 1. deep links ----------

  async tryOpenLink(l: ProbeLink): Promise<void> {
    const opts: OpenLinkOptions = { appLinkingOnly: false };
    try {
      await this.ctx.openLink(l.url, opts);
      this.log(`openLink OK: ${l.title} (did APKOrbit in 卓易通 open?)`);
    } catch (e) {
      this.log(`openLink FAILED: ${l.title}: ${this.errText(e)}`);
    }
  }

  async tryViewData(l: ProbeLink): Promise<void> {
    const want: Want = { action: 'ohos.want.action.viewData', uri: l.url };
    try {
      await this.ctx.startAbility(want);
      this.log(`startAbility(viewData) OK: ${l.title}`);
    } catch (e) {
      this.log(`startAbility(viewData) FAILED: ${l.title}: ${this.errText(e)}`);
    }
  }

  // ---------- 2. APK hand-off ----------

  async pickApk(): Promise<void> {
    try {
      const opts = new picker.DocumentSelectOptions();
      opts.maxSelectNumber = 1;
      const uris: string[] = await new picker.DocumentViewPicker(this.ctx).select(opts);
      if (uris.length === 0) {
        this.log('No file picked.');
        return;
      }
      const dest = `${this.ctx.filesDir}/probe.apk`;
      const src = fileIo.openSync(uris[0], fileIo.OpenMode.READ_ONLY);
      fileIo.copyFileSync(src.fd, dest);
      fileIo.closeSync(src);
      this.apkPath = dest;
      this.log(`Picked ${uris[0]} -> ${fileIo.statSync(dest).size} bytes in sandbox`);
    } catch (e) {
      this.log(`Pick FAILED: ${this.errText(e)}`);
    }
  }

  async openApk(): Promise<void> {
    if (!this.requireApk()) {
      return;
    }
    const want: Want = {
      action: 'ohos.want.action.viewData',
      uri: fileUri.getUriFromPath(this.apkPath),
      type: APK_MIME,
      flags: wantConstant.Flags.FLAG_AUTH_READ_URI_PERMISSION,
    };
    try {
      await this.ctx.startAbility(want);
      this.log('Open APK (viewData) OK: which app opened it? Did 卓易通 offer to install?');
    } catch (e) {
      this.log(`Open APK (viewData) FAILED: ${this.errText(e)}`);
    }
  }

  async shareApk(): Promise<void> {
    if (!this.requireApk()) {
      return;
    }
    try {
      const data = new systemShare.SharedData({ utd: this.apkUtd(), uri: fileUri.getUriFromPath(this.apkPath) });
      const controller = new systemShare.ShareController(data);
      await controller.show(this.ctx, {
        previewMode: systemShare.SharePreviewMode.DEFAULT,
        selectionMode: systemShare.SelectionMode.SINGLE,
      });
      this.log('Share panel shown: is 卓易通 (or an app inside it) listed?');
    } catch (e) {
      this.log(`Share FAILED: ${this.errText(e)}`);
    }
  }

  async saveToDownloads(): Promise<void> {
    if (!this.requireApk()) {
      return;
    }
    try {
      const opts = new picker.DocumentSaveOptions();
      opts.newFileNames = ['OrbitProbe.apk'];
      const uris: string[] = await new picker.DocumentViewPicker(this.ctx).save(opts);
      if (uris.length === 0) {
        this.log('Save cancelled.');
        return;
      }
      const src = fileIo.openSync(this.apkPath, fileIo.OpenMode.READ_ONLY);
      const dst = fileIo.openSync(uris[0], fileIo.OpenMode.WRITE_ONLY | fileIo.OpenMode.TRUNC);
      fileIo.copyFileSync(src.fd, dst.fd);
      fileIo.closeSync(src);
      fileIo.closeSync(dst);
      this.log(`Saved to ${uris[0]}: can a file manager inside 卓易通 see it?`);
    } catch (e) {
      this.log(`Save FAILED: ${this.errText(e)}`);
    }
  }

  // ---------- 3. loopback / LAN HTTP server ----------

  async startServer(): Promise<void> {
    if (this.server !== null) {
      return;
    }
    const server = socket.constructTCPSocketServerInstance();
    try {
      await server.listen({ address: '0.0.0.0', port: PORT, family: 1 });
      server.on('connect', (client: socket.TCPSocketConnection) => {
        this.onClient(client);
      });
      this.server = server;
      this.serverOn = true;
      this.log(`HTTP server on port ${PORT}. In a browser INSIDE 卓易通 open http://127.0.0.1:${PORT}`);
      this.logAddresses();
    } catch (e) {
      this.log(`Server FAILED: ${this.errText(e)}`);
    }
  }

  onClient(client: socket.TCPSocketConnection): void {
    client.getRemoteAddress()
      .then((a: socket.NetAddress) => this.log(`✅ Connection from ${a.address}:${a.port}`))
      .catch((e: BusinessError) => this.log(`Connection (address unknown): ${this.errText(e)}`));
    client.on('message', (msg: socket.SocketMessageInfo) => {
      const text = util.TextDecoder.create('utf-8').decodeToString(new Uint8Array(msg.message));
      const requestLine = text.split('\r\n')[0];
      this.log(`HTTP request: ${requestLine}`);
      const parts = requestLine.split(' ');
      this.respond(client, parts.length > 1 ? parts[1] : '/');
    });
  }

  async respond(client: socket.TCPSocketConnection, path: string): Promise<void> {
    try {
      if (path.startsWith('/app.apk') && this.apkPath !== '') {
        const size = fileIo.statSync(this.apkPath).size;
        await client.send({
          data: `HTTP/1.1 200 OK\r\nContent-Type: ${APK_MIME}\r\nContent-Length: ${size}\r\n` +
            `Content-Disposition: attachment; filename="OrbitProbe.apk"\r\nConnection: close\r\n\r\n`,
        });
        const f = fileIo.openSync(this.apkPath, fileIo.OpenMode.READ_ONLY);
        const buf = new ArrayBuffer(64 * 1024);
        let sent = 0;
        while (sent < size) {
          const n = fileIo.readSync(f.fd, buf, { offset: sent });
          if (n <= 0) {
            break;
          }
          await client.send({ data: buf.slice(0, n) });
          sent += n;
        }
        fileIo.closeSync(f);
        this.log(`✅ Served APK over HTTP (${sent} bytes)`);
      } else {
        const link = this.apkPath !== '' ? '<p><a href="/app.apk">Download the picked APK</a></p>' : '';
        const body = '<html><head><meta name="viewport" content="width=device-width"></head>' +
          '<body style="font-family:sans-serif"><h1>OrbitProbe ✅</h1>' +
          `<p>The native HAP is reachable from here.</p>${link}</body></html>`;
        const bytes = new util.TextEncoder().encodeInto(body);
        await client.send({
          data: `HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.length}\r\nConnection: close\r\n\r\n`,
        });
        await client.send({ data: bytes.buffer });
      }
    } catch (e) {
      this.log(`Response FAILED: ${this.errText(e)}`);
    } finally {
      client.close().catch((e: BusinessError) => hilog.warn(0x0000, TAG, 'close: %{public}s', e.message));
    }
  }

  // ---------- 4. clipboard ----------

  async copyMarker(): Promise<void> {
    const marker = `ORBIT-PROBE-${Math.floor(Math.random() * 1000000)}`;
    try {
      await pasteboard.getSystemPasteboard().setData(pasteboard.createData(pasteboard.MIMETYPE_TEXT_PLAIN, marker));
      this.log(`Clipboard = ${marker}. Paste it into any text field inside 卓易通: does it match?`);
    } catch (e) {
      this.log(`Clipboard FAILED: ${this.errText(e)}`);
    }
  }

  async copyReport(): Promise<void> {
    const report = [...this.logs].reverse().join('\n');
    try {
      await pasteboard.getSystemPasteboard().setData(pasteboard.createData(pasteboard.MIMETYPE_TEXT_PLAIN, report));
      this.log('Report copied: paste it to Claude.');
    } catch (e) {
      this.log(`Copy report FAILED: ${this.errText(e)}`);
    }
  }

  // ---------- UI ----------

  @Builder
  section(title: string) {
    Text(title)
      .fontSize(15)
      .fontWeight(FontWeight.Medium)
      .fontColor('#9DB8FF')
      .width('100%')
      .margin({ top: 14 })
  }

  build() {
    Column() {
      Text('OrbitProbe')
        .fontSize(26)
        .fontWeight(FontWeight.Bold)
        .fontColor(Color.White)
        .margin({ top: 20 })
      Text('HarmonyOS ↔ 卓易通 link tests')
        .fontSize(13)
        .fontColor('#8890A8')
        .margin({ bottom: 6 })

      Scroll() {
        Column({ space: 8 }) {
          this.section('1 · Deep links (APKOrbit installed in 卓易通)')
          ForEach(LINKS, (l: ProbeLink) => {
            Row({ space: 8 }) {
              Button(`openLink ${l.title}`)
                .fontSize(12)
                .layoutWeight(1)
                .onClick(() => {
                  this.tryOpenLink(l);
                })
              Button('viewData')
                .fontSize(12)
                .onClick(() => {
                  this.tryViewData(l);
                })
            }
            .width('100%')
          }, (l: ProbeLink) => l.url)

          this.section('2 · APK hand-off')
          Button(this.apkPath === '' ? 'Pick an APK file' : 'APK picked ✓ (pick another)')
            .width('100%')
            .onClick(() => {
              this.pickApk();
            })
          Button('Open APK (viewData)')
            .width('100%')
            .onClick(() => {
              this.openApk();
            })
          Button('Share APK (system share)')
            .width('100%')
            .onClick(() => {
              this.shareApk();
            })
          Button('Save a copy to Downloads')
            .width('100%')
            .onClick(() => {
              this.saveToDownloads();
            })

          this.section('3 · Loopback / LAN')
          Button(this.serverOn ? `Server running on :${PORT}` : 'Start HTTP server')
            .width('100%')
            .enabled(!this.serverOn)
            .onClick(() => {
              this.startServer();
            })

          this.section('4 · Clipboard')
          Button('Copy a marker to the clipboard')
            .width('100%')
            .onClick(() => {
              this.copyMarker();
            })

          this.section('Results')
          Button('Copy full report')
            .width('100%')
            .backgroundColor('#2E7D32')
            .onClick(() => {
              this.copyReport();
            })
          ForEach(this.logs, (line: string) => {
            Text(line)
              .fontSize(12)
              .fontFamily('monospace')
              .fontColor('#D8DEF0')
              .width('100%')
          }, (line: string, i: number) => `${i}-${line}`)
        }
        .padding(12)
      }
      .layoutWeight(1)
      .align(Alignment.Top)
    }
    .width('100%')
    .height('100%')
    .backgroundColor('#121830')
  }
}
