package com.mrtovo.repository.achat;

import com.mrtovo.entity.achat.CategorieArticle;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategorieArticleRepository extends JpaRepository<CategorieArticle, Integer> {

    List<CategorieArticle> findAllByOrderByLibelleAsc();
}
