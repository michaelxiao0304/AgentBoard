package com.board.domain.repository;

import com.board.domain.entity.ChannelMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ChannelMessageRepository extends JpaRepository<ChannelMessage, String> {

    List<ChannelMessage> findByStatus(String status);
}
