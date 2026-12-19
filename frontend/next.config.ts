import type { NextConfig } from "next";

// 백엔드(Spring) 주소. 없으면 로컬 기본값. .env.local에 BACKEND_URL=... 로 바꿀 수 있다.
const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

const nextConfig: NextConfig = {
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
  // 브라우저는 같은 주소(:3000)의 /api로 요청하고, Next.js가 백엔드로 넘긴다. 그래서 CORS 설정이 필요 없다.
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${backendUrl}/api/:path*` }];
  },
};

export default nextConfig;
