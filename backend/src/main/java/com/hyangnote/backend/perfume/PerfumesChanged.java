package com.hyangnote.backend.perfume;

/**
 * 향수를 추가하거나 고치거나 지웠다는 알림. 향수 목록을 메모리에 들고 있는 곳(TasteService, ConsultService)이 커밋 뒤에 받아 새로 읽는다.
 * similarity: 비슷한 향수도 다시 계산해야 하는지 (추가, 삭제, 재료·계열·브랜드·이름 바꾸기. 이름이 비슷한 다른 버전은 서로 추천하지 않는다)
 */
public record PerfumesChanged(boolean similarity) {
}
