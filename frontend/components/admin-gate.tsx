"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { type ReactNode, useEffect, useState } from "react";
import { EmptyState } from "@/components/empty-state";
import { buttonVariants } from "@/components/ui/button";
import { getMe, type Me } from "@/lib/auth";

// 관리자가 아니면 내용을 그리지 않는다. 실제로 막는 것은 서버다 (/api/admin/**).
export function AdminGate({ children }: { children: ReactNode }) {
  const router = useRouter();
  const [role, setRole] = useState<Me["role"] | null>(null);

  useEffect(() => {
    getMe().then(
      (me) => (me ? setRole(me.role) : router.replace("/login")),
      () => setRole("USER"),
    );
  }, [router]);

  if (!role) return <p className="text-sm text-muted-foreground">불러오는 중…</p>;
  if (role !== "ADMIN")
    return (
      <EmptyState
        heading="h1"
        title="관리자만 볼 수 있어요"
        action={
          <Link href="/" className={buttonVariants()}>
            메인으로 가기
          </Link>
        }
      />
    );
  return children;
}
