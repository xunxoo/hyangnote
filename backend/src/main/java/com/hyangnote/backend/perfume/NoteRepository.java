package com.hyangnote.backend.perfume;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface NoteRepository extends JpaRepository<Note, Long> {
    Optional<Note> findByName(String name);
}
