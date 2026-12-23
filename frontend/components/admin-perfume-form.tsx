"use client";

import { X } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { squash } from "@/components/brand-select";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import {
  allNotes,
  errorText,
  getNotes,
  getPerfumeForm,
  getSuggestion,
  savePerfume,
  type NoteOption,
  type Notes,
  type PerfumeForm,
} from "@/lib/admin";
import { getBrands, type Brand } from "@/lib/api";
import { CONCENTRATION_CODES, concentrationLabel, FAMILIES, GENDERS, SEASONS, TIMES } from "@/lib/labels";
import { FEEL_CODES, feelWord } from "@/lib/scent-summary";

type Request = { id: number | null; brand: string; name: string };

const NEW_BRAND = "new";
const MAX_TEXT = 100; // 백엔드 AdminPerfumeService와 같다
const MATCHES = 8;
const STAGES: { key: keyof Notes; label: string }[] = [
  { key: "top", label: "탑" },
  { key: "middle", label: "미들" },
  { key: "base", label: "베이스" },
  { key: "unstaged", label: "구분 없음" },
];
const PRIORITY = [
  { code: "true", label: "켜기" },
  { code: "false", label: "끄기" },
];
const select = "h-11 w-full border border-input bg-white px-3 text-base focus-visible:border-foreground focus-visible:outline-hidden";
const hangul = (s: string) => /[가-힣]/.test(s);

/** 요청에 적힌 브랜드와 이름으로 채운 빈 화면. 있는 브랜드면 고르고, 한글이면 한글 칸에 넣는다. */
function emptyForm(request: Request, brands: Brand[]): PerfumeForm {
  const q = squash(request.brand);
  const brand = q ? brands.find((b) => squash(b.name) === q || squash(b.nameKo ?? "") === q) : undefined;
  return {
    brandId: brand?.id ?? null,
    brandName: brand || !q ? null : hangul(q) ? "" : request.brand,
    brandNameKo: !brand && hangul(q) ? request.brand : null,
    name: hangul(request.name) ? "" : request.name,
    nameKo: hangul(request.name) ? request.name : null,
    concentration: null,
    notes: { top: [], middle: [], base: [], unstaged: [] },
    gender: null,
    family: null,
    character: [],
    seasons: [],
    timesOfDay: [],
    priority: false,
    requestId: request.id,
    officialUrl: null,
    brandOfficialUrl: brand?.officialUrl ?? null,
  };
}

/** 향수 추가(id가 null)와 고치기 */
export function AdminPerfumeForm({ id, request = { id: null, brand: "", name: "" } }: { id: number | null; request?: Request }) {
  const [data, setData] = useState<{ brands: Brand[]; notes: NoteOption[]; form: PerfumeForm } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const { id: requestId, brand, name } = request;

  useEffect(() => {
    Promise.all([getBrands(), getNotes(), id === null ? null : getPerfumeForm(id)]).then(
      ([brands, notes, saved]) =>
        setData({
          brands: brands.sort((a, b) => (a.nameKo ?? a.name).localeCompare(b.nameKo ?? b.name, "ko")),
          notes,
          form: saved ?? emptyForm({ id: requestId, brand, name }, brands),
        }),
      (e) => setError(errorText(e)),
    );
  }, [id, requestId, brand, name]);

  return (
    <div className="mx-auto max-w-2xl">
      <h1 className="text-center text-[28px] sm:text-[38px]">{id === null ? "향수 추가" : "향수 고치기"}</h1>
      {error ? (
        <div className="mt-10 text-center">
          <p role="alert" className="text-destructive">
            {error}
          </p>
          <Link href="/admin" className={`${buttonVariants()} mt-6`}>
            관리자 화면으로 가기
          </Link>
        </div>
      ) : data ? (
        <Fields id={id} {...data} />
      ) : (
        <p className="mt-10 text-sm text-muted-foreground">불러오는 중…</p>
      )}
    </div>
  );
}

function Fields({ id, brands, notes, form: initial }: { id: number | null; brands: Brand[]; notes: NoteOption[]; form: PerfumeForm }) {
  const router = useRouter();
  const [form, setForm] = useState(initial);
  // 직접 고른 칸은 제안으로 덮어쓰지 않는다. 고치기 화면은 저장한 값을 모두 직접 고른 것으로 본다.
  // 시간대가 비어 있는 향수(이 칸이 생기기 전에 추가한 것)는 고치기 화면을 열 때 제안으로 채운다.
  const [touched, setTouched] = useState({
    character: id !== null,
    family: id !== null,
    seasons: id !== null,
    timesOfDay: initial.timesOfDay.length > 0,
  });
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const lastSuggest = useRef(0);
  const change = (part: Partial<PerfumeForm>) => {
    setError(null); // 앞서 저장하지 못한 이유는 값을 바꾸면 지운다
    setForm((f) => ({ ...f, ...part }));
  };

  useEffect(() => {
    if (id !== null && initial.timesOfDay.length === 0) void suggest(allNotes(initial.notes), touched);
    // eslint-disable-next-line react-hooks/exhaustive-deps -- 화면을 열 때 한 번만
  }, []);

  async function suggest(selected: string[], keep: typeof touched) {
    const turn = ++lastSuggest.current;
    try {
      const s = selected.length ? await getSuggestion(selected) : { character: [], family: null, seasons: [], timesOfDay: [] };
      if (turn !== lastSuggest.current) return; // 그사이 재료를 또 바꿨다
      setForm((f) => ({
        ...f,
        ...(!keep.character && { character: s.character }),
        ...(!keep.family && { family: s.family }),
        ...(!keep.seasons && { seasons: s.seasons }),
        ...(!keep.timesOfDay && { timesOfDay: s.timesOfDay }),
      }));
    } catch (e) {
      setError(errorText(e));
    }
  }

  function choose(part: Partial<Pick<PerfumeForm, "character" | "family" | "seasons" | "timesOfDay">>) {
    lastSuggest.current++; // 오고 있는 제안이 방금 고른 값을 덮어쓰지 않게
    setTouched((t) => ({ ...t, ...Object.fromEntries(Object.keys(part).map((k) => [k, true])) }));
    change(part);
  }

  function changeNotes(stage: keyof Notes, names: string[]) {
    const next = { ...form.notes, [stage]: names };
    change({ notes: next });
    void suggest(allNotes(next), touched);
  }

  async function save() {
    setBusy(true);
    setError(null);
    try {
      await savePerfume(id, form);
      router.push("/admin");
    } catch (e) {
      setError(errorText(e));
      setBusy(false);
    }
  }

  const newBrand = form.brandId === null && form.brandName !== null;
  const toggle = (values: string[], code: string) => (values.includes(code) ? values.filter((v) => v !== code) : [...values, code]);

  return (
    <form
      className="mt-10 space-y-8"
      onSubmit={(e) => {
        e.preventDefault();
        void save();
      }}
    >
      <Field label="브랜드">
        <select
          className={select}
          required
          value={newBrand ? NEW_BRAND : (form.brandId ?? "")}
          onChange={(e) =>
            change(
              e.target.value === NEW_BRAND
                ? { brandId: null, brandName: "", brandNameKo: null, brandOfficialUrl: null }
                : {
                    brandId: Number(e.target.value),
                    brandName: null,
                    brandNameKo: null,
                    brandOfficialUrl: brands.find((b) => b.id === Number(e.target.value))?.officialUrl ?? null,
                  },
            )
          }
        >
          <option value="" disabled>
            브랜드를 골라 주세요
          </option>
          <option value={NEW_BRAND}>새 브랜드 적기</option>
          {brands.map((b) => (
            <option key={b.id} value={b.id}>
              {b.nameKo ? `${b.nameKo} (${b.name})` : b.name}
            </option>
          ))}
        </select>
      </Field>
      {newBrand && (
        <div className="grid gap-8 sm:grid-cols-2 sm:gap-6">
          <Field label="새 브랜드 영어 이름">
            <Input required maxLength={MAX_TEXT} value={form.brandName ?? ""} onChange={(e) => change({ brandName: e.target.value })} />
          </Field>
          <Field label="새 브랜드 한글 이름 (없으면 비워 두기)">
            <Input maxLength={MAX_TEXT} value={form.brandNameKo ?? ""} onChange={(e) => change({ brandNameKo: e.target.value })} />
          </Field>
        </div>
      )}
      {(newBrand || form.brandId !== null) && (
        <Field label="브랜드 공식 사이트 (이 브랜드의 모든 향수에 쓰여요. 없으면 비워 두기)">
          <UrlInput value={form.brandOfficialUrl} onChange={(v) => change({ brandOfficialUrl: v })} />
        </Field>
      )}
      <div className="grid gap-8 sm:grid-cols-2 sm:gap-6">
        <Field label="영어 이름">
          <Input required maxLength={MAX_TEXT} value={form.name} onChange={(e) => change({ name: e.target.value })} />
        </Field>
        <Field label="한글 이름 (없으면 비워 두기)">
          <Input maxLength={MAX_TEXT} value={form.nameKo ?? ""} onChange={(e) => change({ nameKo: e.target.value })} />
        </Field>
      </div>
      <Field label="종류">
        <select className={select} value={form.concentration ?? ""} onChange={(e) => change({ concentration: e.target.value || null })}>
          <option value="">모름</option>
          {CONCENTRATION_CODES.map((c) => (
            <option key={c} value={c}>
              {concentrationLabel(c)} ({c})
            </option>
          ))}
        </select>
      </Field>

      <Field label="이 향수의 공식 사이트 주소 (없으면 브랜드 주소로 열려요)">
        <UrlInput value={form.officialUrl} onChange={(v) => change({ officialUrl: v })} />
      </Field>

      <Group title="재료" hint="한글이나 영어로 찾아서 골라 주세요. 순서대로 화면에 나와요.">
        <div className="space-y-6">
          {STAGES.map((s) => (
            <NotePicker key={s.key} label={s.label} options={notes} value={form.notes[s.key]} onChange={(v) => changeNotes(s.key, v)} />
          ))}
        </div>
      </Group>

      <div className="border border-border px-5 py-4">
        <p>향 느낌, 계열, 계절, 시간대는 재료를 보고 미리 채운 제안이에요. 맞는지 보고 고쳐 주세요.</p>
        <Button
          variant="link"
          disabled={allNotes(form.notes).length === 0}
          onClick={() => {
            const none = { character: false, family: false, seasons: false, timesOfDay: false };
            setTouched(none);
            setError(null);
            void suggest(allNotes(form.notes), none);
          }}
        >
          재료로 다시 채우기
        </Button>
      </div>

      <Group title="향 느낌" hint="고른 순서대로 앞의 두 개가 카드 문장이 돼요.">
        <Choices type="checkbox" name="character" options={FEEL_CODES.map((c) => ({ code: c, label: feelWord(c) }))} selected={form.character}
          onSelect={(c) => choose({ character: toggle(form.character, c) })} />
        {form.character.length > 0 && <p className="mt-2 text-sm text-muted-foreground">순서: {form.character.map(feelWord).join(", ")}</p>}
      </Group>
      <Group title="계열">
        <Choices type="radio" name="family" options={FAMILIES} selected={form.family ? [form.family] : []} onSelect={(c) => choose({ family: c })} />
      </Group>
      <Group title="계절">
        <Choices type="checkbox" name="seasons" options={SEASONS} selected={form.seasons} onSelect={(c) => choose({ seasons: toggle(form.seasons, c) })} />
      </Group>
      <Group title="시간대">
        <Choices type="checkbox" name="timesOfDay" options={TIMES} selected={form.timesOfDay} onSelect={(c) => choose({ timesOfDay: toggle(form.timesOfDay, c) })} />
      </Group>
      <Group title="성별" hint="브랜드가 누구용으로 파는지예요.">
        <Choices type="radio" name="gender" options={GENDERS} selected={form.gender ? [form.gender] : []}
          onSelect={(c) => change({ gender: c as PerfumeForm["gender"] })} />
      </Group>
      <Group title="먼저 추천" hint="켜면 찜이 많은 향수 다음으로 앞에 나와요.">
        <Choices type="radio" name="priority" options={PRIORITY} selected={[String(form.priority)]} onSelect={(c) => change({ priority: c === "true" })} />
      </Group>

      <div className="text-center">
        {error && (
          <p role="alert" className="mb-4 text-destructive">
            {error}
          </p>
        )}
        <Button type="submit" disabled={busy}>
          {id === null ? "향수 추가하기" : "고친 내용 저장하기"}
        </Button>
      </div>
    </form>
  );
}

// 공식 사이트 주소. https만 받는다 (서버도 확인한다).
function UrlInput({ value, onChange }: { value: string | null; onChange: (value: string) => void }) {
  return (
    <Input type="url" pattern="https://.+" title="https://로 시작하는 주소를 적어 주세요" maxLength={500} placeholder="https://"
      value={value ?? ""} onChange={(e) => onChange(e.target.value)} />
  );
}

function Field({ label, children }: { label: string; children: ReactNode }) {
  return (
    <label className="block space-y-2">
      <span>{label}</span>
      {children}
    </label>
  );
}

function Group({ title, hint, children }: { title: string; hint?: string; children: ReactNode }) {
  return (
    <fieldset className="border-t border-border pt-6">
      <legend className="float-left w-full font-heading text-[19px]">{title}</legend>
      <div className="clear-both">
        {hint && <p className="mb-3 text-sm text-muted-foreground">{hint}</p>}
        {children}
      </div>
    </fieldset>
  );
}

// 하나(radio) 또는 여러 개(checkbox) 고르기. 고른 것은 밑줄로 보인다.
function Choices({ type, name, options, selected, onSelect }: {
  type: "radio" | "checkbox";
  name: string;
  options: { code: string; label: string }[];
  selected: string[];
  onSelect: (code: string) => void;
}) {
  return (
    <div className="flex flex-wrap gap-x-6">
      {options.map((o) => (
        <label key={o.code} className="relative flex min-h-11 min-w-11 cursor-pointer items-center">
          <input type={type} name={name} checked={selected.includes(o.code)} onChange={() => onSelect(o.code)} className="peer sr-only" />
          <span className="border-b border-transparent py-1 text-muted-foreground outline-offset-3 outline-foreground peer-checked:border-foreground peer-checked:text-foreground peer-focus-visible:outline-2 hover:text-foreground">
            {o.label}
          </span>
        </label>
      ))}
    </div>
  );
}

// 재료 한 단계: 고른 재료(누르면 빠진다)와 검색칸. 목록에 있는 재료만 고를 수 있다.
function NotePicker({ label, options, value, onChange }: { label: string; options: NoteOption[]; value: string[]; onChange: (names: string[]) => void }) {
  const [query, setQuery] = useState("");
  const input = useRef<HTMLInputElement>(null);
  const q = squash(query);
  // 정확히 같은 이름, 그 글자로 시작하는 이름, 나머지 순
  const rank = (o: NoteOption) => {
    const names = [squash(o.name), squash(o.english)];
    return names.includes(q) ? 0 : names.some((n) => n.startsWith(q)) ? 1 : 2;
  };
  const found = q
    ? options
        .filter((o) => !value.includes(o.name) && (squash(o.name).includes(q) || squash(o.english).includes(q)))
        .sort((a, b) => rank(a) - rank(b))
        .slice(0, MATCHES)
    : [];
  const add = (name: string) => {
    onChange([...value, name]);
    setQuery("");
    input.current?.focus();
  };
  return (
    <div>
      <p id={`note-${label}`}>{label}</p>
      {value.length > 0 && (
        <ul aria-labelledby={`note-${label}`} className="mt-2 flex flex-wrap gap-2">
          {value.map((n) => (
            <li key={n}>
              <button
                type="button"
                onClick={() => onChange(value.filter((v) => v !== n))}
                aria-label={`${n} 빼기`}
                className="inline-flex min-h-11 items-center gap-2 border border-foreground px-3 text-[15px]"
              >
                {n}
                <X aria-hidden className="size-4 stroke-[1.3]" />
              </button>
            </li>
          ))}
        </ul>
      )}
      <Input
        ref={input}
        type="search"
        value={query}
        onChange={(e) => setQuery(e.target.value)}
        onKeyDown={(e) => {
          // 한글을 조합하는 중의 Enter는 글자를 끝내는 것이라 고르지 않는다. 어느 쪽이든 저장되지는 않게 막는다
          if (e.key !== "Enter") return;
          e.preventDefault();
          if (!e.nativeEvent.isComposing && found[0]) add(found[0].name);
        }}
        placeholder="예: 베르가못, Rose…"
        autoComplete="off"
        aria-label={`${label} 재료 찾기`}
        className="mt-2"
      />
      {q && (
        <ul className="border-x border-b border-border">
          {found.map((o) => (
            <li key={o.name}>
              <button type="button" onClick={() => add(o.name)} className="flex min-h-11 w-full items-center gap-2 px-4 text-left hover:bg-muted">
                {o.name}
                <span className="text-sm text-muted-foreground">{o.english}</span>
              </button>
            </li>
          ))}
          {found.length === 0 && <li className="px-4 py-2.5 text-muted-foreground">목록에 없는 재료예요.</li>}
        </ul>
      )}
    </div>
  );
}
