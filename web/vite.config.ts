import { defineConfig, type Plugin } from "vite";
import preact from "@preact/preset-vite";

const RELAY = "https://doran-relay.jeiel85.workers.dev";

/**
 * 배포본에만 엄격한 CSP를 넣습니다(DECISIONS.md D-43). 개발 서버는 HMR이 인라인 스크립트를 써서 넣지 않습니다.
 * 외부 스크립트·글꼴·이미지 없이 자기 파일(글꼴 포함)과 중계 서버만 부릅니다.
 */
function csp(): Plugin {
  const policy = [
    "default-src 'none'",
    "script-src 'self'",
    "style-src 'self'",
    "img-src 'self' blob: data:",
    "font-src 'self'",
    `connect-src ${RELAY}`,
    "manifest-src 'self'",
    "base-uri 'none'",
    "form-action 'none'",
  ].join("; ");
  return {
    name: "doran-csp",
    apply: "build",
    transformIndexHtml: (html) =>
      html.replace("<!--csp-->", `<meta http-equiv="Content-Security-Policy" content="${policy}">`),
  };
}

export default defineConfig({
  base: "/doran/app/",
  plugins: [preact({ prefreshEnabled: false }), csp()],
  define: { __RELAY__: JSON.stringify(process.env.DORAN_RELAY ?? RELAY) },
  build: { outDir: "../docs/app", emptyOutDir: true, assetsInlineLimit: 0, sourcemap: false },
  server: { port: 5173, strictPort: true },
});
