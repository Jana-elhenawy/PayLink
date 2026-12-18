package com.paylink.biller.callback.repository;

import com.paylink.biller.callback.entity.CallbackEventEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CallbackEventRepository extends JpaRepository<CallbackEventEntity, UUID> {

  boolean existsByEventKey(String eventKey);

  Optional<CallbackEventEntity> findByEventKey(String eventKey);
}
