import Link from "next/link";

const link = "inline-flex min-h-11 items-center hover:underline hover:underline-offset-4";

// 모든 화면의 맨 아래. 왼쪽 로고와 한 줄 소개, 오른쪽 둘러보기·도움말, 얇은 선 아래 작은 글씨. 모바일은 왼쪽 정렬로 쌓는다.
// 문의 메일 주소는 CONTACT_EMAIL 환경 변수에서 읽고, 없으면 문의하기를 숨긴다.
export function SiteFooter() {
  const contact = process.env.CONTACT_EMAIL?.trim();
  return (
    <footer className="border-t border-border px-[18px] pt-[52px] pb-[26px] sm:px-11 sm:pt-[76px] sm:pb-[34px]">
      <div className="flex flex-col gap-10 md:flex-row md:justify-between">
        <div>
          <Link href="/" aria-label="Hyangnote 향노트 홈" className="font-heading text-[27px] leading-tight">
            Hyangnote
          </Link>
          <p className="mt-2 font-light text-muted-foreground">향을 몰라도, 나에게 맞는 향은 있어요</p>
        </div>
        <div className="flex gap-16 sm:gap-24">
          <nav aria-labelledby="footer-browse">
            <h2 id="footer-browse" className="text-[17px]">둘러보기</h2>
            <ul className="mt-2 font-light text-muted-foreground">
              <li><Link href="/taste" className={link}>취향 테스트</Link></li>
              <li><Link href="/consult" className={link}>향 상담</Link></li>
              <li><Link href="/perfumes" className={link}>향수 찾기</Link></li>
            </ul>
          </nav>
          <nav aria-labelledby="footer-help">
            <h2 id="footer-help" className="text-[17px]">도움말</h2>
            <ul className="mt-2 font-light text-muted-foreground">
              {contact && <li><a href={`mailto:${contact}`} className={link}>문의하기</a></li>}
              <li><Link href="/terms" className={link}>이용약관</Link></li>
              <li><Link href="/privacy" className={link}>개인정보처리방침</Link></li>
            </ul>
          </nav>
        </div>
      </div>
      <div className="mt-10 flex flex-col gap-1 border-t border-border pt-5 text-sm text-muted-foreground sm:mt-14 sm:flex-row sm:flex-wrap sm:gap-x-6">
        <p>© 2026 향노트</p>
        <p>
          향수 데이터:{" "}
          <a href="https://www.scento.com/perfume-database" className="underline underline-offset-4">
            Scento
          </a>{" "}
          (CC BY 4.0)
        </p>
        <p>향수 사진은 향을 표현한 이미지예요</p>
      </div>
    </footer>
  );
}
