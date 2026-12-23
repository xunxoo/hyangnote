package com.hyangnote.backend.perfume;

/** 향수를 추가하거나 고쳤다는 알림. 향수 목록을 메모리에 들고 있는 곳(TasteService, ConsultService)이 커밋 뒤에 받아 새로 읽는다. */
public record PerfumesChanged() {
}
