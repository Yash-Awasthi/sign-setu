// Entry for the app's WebView: window.signsetu takes commands, window.Android hears back.
import { AvatarStage, type Clip, type Play, type View } from "./stage";

declare global {
  interface Window {
    signsetu: {
      play(p: Play): void;
      mode(m: { idle?: boolean; glance?: boolean }): void;
      clip(c: Clip): void;
      view(v: View): void;
      snapshot(key: string): void;
    };
    Android?: { ready(): void; finished(token: number): void; snapshot(key: string, url: string): void };
  }
}

const canvas = document.querySelector("canvas")!;
const stage = new AvatarStage(canvas, (token) => window.Android?.finished(token));
window.signsetu = {
  play: (p) => stage.play(p),
  mode: (m) => stage.mode(m),
  clip: (c) => stage.clip(c),
  view: (v) => stage.setView(v),
  snapshot: (key) => void stage.snapshot().then((url) => window.Android?.snapshot(key, url)),
};
const fit = () => stage.resize(canvas.clientWidth, canvas.clientHeight);
new ResizeObserver(fit).observe(canvas);
fit();
// Ready once a frame with the character is on screen, so the app can drop its stand-in without a blank moment.
void stage.load("model.vrm").then(() => requestAnimationFrame(() => requestAnimationFrame(() => window.Android?.ready())));
