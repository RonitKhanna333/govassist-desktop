CREATE TABLE IF NOT EXISTS profile (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  name VARCHAR(100) NOT NULL,
  relation VARCHAR(30) NULL,
  owner_id BIGINT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_profile_owner FOREIGN KEY (owner_id) REFERENCES profile (id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS profile_answer (
  profile_id BIGINT NOT NULL,
  attribute VARCHAR(80) NOT NULL,
  value_type VARCHAR(8) NOT NULL,
  answer_value VARCHAR(100) NOT NULL,
  PRIMARY KEY (profile_id, attribute),
  CONSTRAINT fk_answer_profile FOREIGN KEY (profile_id) REFERENCES profile (id) ON DELETE CASCADE
);
