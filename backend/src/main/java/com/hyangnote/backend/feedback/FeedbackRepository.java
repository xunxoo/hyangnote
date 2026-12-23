package com.hyangnote.backend.feedback;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.hyangnote.backend.feedback.Feedback.Feature;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {

    interface Counts {
        Feature getFeature();

        long getTotal();

        long getTotalGood();

        long getRecent();

        long getRecentGood();
    }

    /** 기능마다 전체와 since부터의 답 수. 답이 없는 기능은 나오지 않는다. */
    @Query("""
            select f.feature as feature, count(f) as total,
                sum(case when f.good = true then 1 else 0 end) as totalGood,
                sum(case when f.createdOn >= :since then 1 else 0 end) as recent,
                sum(case when f.createdOn >= :since and f.good = true then 1 else 0 end) as recentGood
            from Feedback f group by f.feature""")
    List<Counts> countByFeature(LocalDate since);

    List<Feedback> findTop20ByGoodFalseOrderByIdDesc();
}
