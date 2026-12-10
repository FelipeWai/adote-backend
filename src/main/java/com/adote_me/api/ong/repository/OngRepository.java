package com.adote_me.api.ong.repository;

import com.adote_me.api.ong.entity.Ong;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OngRepository extends JpaRepository<Ong, Long> {

    Boolean existsByCnpj(String cnpj);

}
