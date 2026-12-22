import type { NextConfig } from "next";

// 백엔드(Spring) 주소. 없으면 로컬 기본값. .env.local에 BACKEND_URL=... 로 바꿀 수 있다.
const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

const nextConfig: NextConfig = {
  // 허용하는 사진 품질: 85(기본)와 90(시간별 향 사진). quality를 안 적은 사진은 가장 가까운 85로 맞춰진다.
  images: { qualities: [85, 90] },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  // 브라우저는 같은 주소(:3000)로 요청하고, Next.js가 백엔드로 넘긴다. 그래서 CORS 설정이 필요 없고,
  // 로그인 쿠키(세션)도 프론트 주소에 생긴다.
  // /oauth2/authorization/*: 간편 로그인 시작, /login/oauth2/code/*: 카카오·구글이 로그인 후 돌려보내는 주소
  async rewrites() {
    return [
      { source: "/api/:path*", destination: `${backendUrl}/api/:path*` },
      { source: "/oauth2/:path*", destination: `${backendUrl}/oauth2/:path*` },
      { source: "/login/oauth2/:path*", destination: `${backendUrl}/login/oauth2/:path*` },
    ];
  },
};

export default nextConfig;
