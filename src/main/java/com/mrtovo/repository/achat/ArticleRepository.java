package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ArticleRepository extends JpaRepository<Article, Integer> {

    List<Article> findAllByOrderByLibelleAsc();

    boolean existsByCodeIgnoreCase(String code);

    /** Charge l'article en verrouillant sa ligne : deux mouvements simultanés ne s'écrasent pas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Article a where a.id = :id")
    Optional<Article> verrouiller(Integer id);
}
