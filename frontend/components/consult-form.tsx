"use client";

import { EXAMPLES, MAX_LENGTH } from "@/lib/consult";
import { cn } from "@/lib/utils";

// 밑줄만 있는 입력창과 오른쪽 "찾기". 예시는 누르면 바로 찾는다. 말풍선은 쓰지 않는다.
export function ConsultForm({
  value,
  onChange,
  onSubmit,
  busy = false,
  label = "찾는 향",
  placeholder = "예) 겨울에 니트 입고 뿌릴 포근한 향",
  examples = false,
  className,
}: {
  value: string;
  onChange: (value: string) => void;
  onSubmit: (message: string) => void;
  busy?: boolean;
  label?: string;
  placeholder?: string;
  examples?: boolean;
  className?: string;
}) {
  const submit = (message: string) => {
    const text = message.trim();
    if (!text || busy) return;
    onChange(text);
    onSubmit(text);
  };
  return (
    <div className={cn("mx-auto w-full max-w-xl", className)}>
      {/* 키보드 테두리는 입력창이 아니라 밑줄까지 감싸는 form에 */}
      <form
        className="flex items-end gap-3 border-b border-foreground outline-offset-4 outline-foreground has-[input:focus-visible]:outline-2"
        onSubmit={(e) => {
          e.preventDefault();
          submit(value);
        }}
      >
        <input
          value={value}
          onChange={(e) => onChange(e.target.value)}
          maxLength={MAX_LENGTH}
          placeholder={placeholder}
          aria-label={label}
          autoComplete="off"
          enterKeyHint="search"
          className="h-12 min-w-0 flex-1 bg-transparent text-[17px] font-light placeholder:text-muted-foreground focus-visible:outline-none"
        />
        <button type="submit" disabled={busy} aria-disabled={busy} className="min-h-12 min-w-11 px-1 font-heading text-[17px] disabled:opacity-50">
          찾기
        </button>
      </form>
      {examples && (
        <ul className="mt-5 flex flex-wrap justify-center gap-x-6 gap-y-1">
          {EXAMPLES.map((ex) => (
            <li key={ex}>
              <button
                type="button"
                disabled={busy}
                onClick={() => submit(ex)}
                className="min-h-11 text-muted-foreground underline decoration-1 underline-offset-[6px] hover:text-foreground disabled:opacity-50"
              >
                {ex}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
