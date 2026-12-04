package com.nextloop.ospital.platform.system;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SystemEventRepository extends JpaRepository<SystemEvent, UUID> {}
