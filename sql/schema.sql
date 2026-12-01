-- 实习投递管理系统 建表脚本
-- MySQL 8.0 / utf8mb4
CREATE DATABASE IF NOT EXISTS offerflow DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE offerflow;


-- 幂等重跑：先删旧表再建（开发环境，不保留数据）
DROP TABLE IF EXISTS `attachment`, `resume_version`, `resume_fact`, `resume`, `notification_message`, `interview`, `application_event`, `application`, `position`, `company`, `user`;
-- 1. 用户
CREATE TABLE `user` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `username`   VARCHAR(64)  NOT NULL COMMENT '登录名',
  `password`   VARCHAR(128) NOT NULL COMMENT 'BCrypt 密文',
  `nickname`   VARCHAR(64)  NULL COMMENT '昵称',
  `email`      VARCHAR(128) NULL COMMENT '接收提醒/周报的邮箱',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB COMMENT='用户';

-- 2. 公司
CREATE TABLE `company` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `name`       VARCHAR(128) NOT NULL COMMENT '公司名称',
  `industry`   VARCHAR(64)  NULL COMMENT '行业',
  `note`       VARCHAR(512) NULL COMMENT '备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB COMMENT='公司';

-- 3. 岗位
CREATE TABLE `position` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `company_id` BIGINT UNSIGNED NOT NULL COMMENT '所属公司',
  `title`      VARCHAR(128) NOT NULL COMMENT '岗位名称',
  `jd_url`     VARCHAR(512) NULL COMMENT '招聘链接',
  `jd_text`    MEDIUMTEXT NULL COMMENT 'JD 原文（粘贴/附件抽取），LLM 建档与匹配分析的输入',
  `tags`       VARCHAR(256) NULL COMMENT '标签，逗号分隔：后端/算法/内推等',
  `note`       VARCHAR(512) NULL COMMENT '备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_company` (`company_id`)
) ENGINE=InnoDB COMMENT='岗位';

-- 4. 投递记录（核心表，状态机驱动）
CREATE TABLE `application` (
  `id`                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`             BIGINT UNSIGNED NOT NULL COMMENT '投递人',
  `position_id`         BIGINT UNSIGNED NOT NULL COMMENT '投递岗位',
  `status`              VARCHAR(32) NOT NULL DEFAULT 'SAVED' COMMENT 'SAVED/APPLIED/WRITTEN_TEST/INTERVIEW/OFFER/REJECTED',
  `next_action_deadline` DATETIME NULL COMMENT '下次行动截止时间（笔试/面试 deadline），提醒扫描用',
  `remind_sent`         TINYINT NOT NULL DEFAULT 0 COMMENT '提醒是否已发：0未发 1已发（幂等标记）',
  `credentials`         TEXT NULL COMMENT '投递凭证 JSON，各字段值经 AES-GCM 加密后存储',
  `version`             INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
  `created_at`          DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`          DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_status_deadline` (`status`, `next_action_deadline`) COMMENT '提醒任务扫描索引',
  KEY `idx_position` (`position_id`),
  KEY `idx_user_status` (`user_id`, `status`) COMMENT '漏斗统计索引'
) ENGINE=InnoDB COMMENT='投递记录';

-- 5. 状态流转事件（时间线，事件溯源式记录）
CREATE TABLE `application_event` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `application_id` BIGINT UNSIGNED NOT NULL,
  `from_status`    VARCHAR(32) NOT NULL COMMENT '原状态',
  `to_status`      VARCHAR(32) NOT NULL COMMENT '新状态',
  `user_id`        BIGINT UNSIGNED NOT NULL COMMENT '操作人',
  `remark`         VARCHAR(512) NULL COMMENT '备注（如：三面挂，面试官反馈算法弱）',
  `created_at`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_application_time` (`application_id`, `created_at`)
) ENGINE=InnoDB COMMENT='投递状态流转事件';

-- 6. 面试轮次
CREATE TABLE `interview` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `application_id` BIGINT UNSIGNED NOT NULL,
  `round_no`       TINYINT NOT NULL COMMENT '第几轮',
  `type`           VARCHAR(32) NULL COMMENT '电话/技术/HR/加试',
  `interview_time` DATETIME NULL COMMENT '面试时间',
  `result`         VARCHAR(32) NULL COMMENT '通过/挂/待定',
  `note`           TEXT NULL COMMENT '面经复盘',
  `created_at`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_application` (`application_id`)
) ENGINE=InnoDB COMMENT='面试轮次记录';

-- 7. 校招通知（粘贴群消息 → 规则解析 → 日程）
CREATE TABLE `notification_message` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`       BIGINT UNSIGNED NOT NULL,
  `raw_text`      TEXT NOT NULL COMMENT '粘贴的通知原文',
  `parsed_result` JSON NULL COMMENT '解析结果：公司/岗位/时间/链接/截止',
  `schedule_time` DATETIME NULL COMMENT '解析出的行动时间',
  `processed`     TINYINT NOT NULL DEFAULT 0 COMMENT '0未处理 1已生成日程/投递',
  `created_at`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_time` (`user_id`, `created_at`)
) ENGINE=InnoDB COMMENT='校招通知原文与解析结果';

-- 8. 简历母版
CREATE TABLE `resume` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`    BIGINT UNSIGNED NOT NULL,
  `title`      VARCHAR(128) NOT NULL COMMENT '母版名称，如：后端通用版',
  `content`    MEDIUMTEXT NULL COMMENT '简历正文（Markdown）',
  `file_path`  VARCHAR(512) NULL COMMENT 'PDF 附件路径',
  `is_current` TINYINT NOT NULL DEFAULT 0 COMMENT '是否当前主投版本',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB COMMENT='简历母版';

-- 9. 经历事实库（LLM 定制简历时只允许引用这里的内容，防幻觉）
CREATE TABLE `resume_fact` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `user_id`    BIGINT UNSIGNED NOT NULL,
  `category`   VARCHAR(32) NOT NULL COMMENT 'project/internship/skill/award/education',
  `title`      VARCHAR(128) NOT NULL COMMENT '条目标题，如：XX公司后端实习',
  `content`    TEXT NOT NULL COMMENT '事实描述原文，禁止虚构内容',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_user_category` (`user_id`, `category`)
) ENGINE=InnoDB COMMENT='经历事实库';

-- 11. 岗位附件（导员/群里的招聘简章 PDF、DOCX，含文本抽取结果）
CREATE TABLE `attachment` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `position_id`    BIGINT UNSIGNED NOT NULL COMMENT '所属岗位',
  `user_id`        BIGINT UNSIGNED NOT NULL COMMENT '上传者',
  `file_name`      VARCHAR(256) NOT NULL COMMENT '原始文件名',
  `stored_path`    VARCHAR(512) NOT NULL COMMENT '磁盘相对路径（uploads/{userId}/{uuid}.ext）',
  `mime`           VARCHAR(128) NULL COMMENT 'Content-Type，预览时回写',
  `size`           BIGINT NOT NULL DEFAULT 0 COMMENT '字节数',
  `extracted_text` MEDIUMTEXT NULL COMMENT 'PDF/DOCX 正文抽取结果，扫描件/失败为 NULL',
  `created_at`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_position` (`position_id`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB COMMENT='岗位附件';

-- 10. 简历定制版本（与投递双向关联，可追溯哪家发了哪版）
CREATE TABLE `resume_version` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  `resume_id`      BIGINT UNSIGNED NOT NULL COMMENT '基于哪个母版生成',
  `application_id` BIGINT UNSIGNED NULL COMMENT '关联投递记录',
  `jd_snapshot`    MEDIUMTEXT NULL COMMENT '生成时的 JD 原文快照',
  `model`          VARCHAR(64) NULL COMMENT '生成所用模型',
  `prompt_version` VARCHAR(32) NULL COMMENT 'prompt 版本号',
  `diff_summary`   TEXT NULL COMMENT '与母版的差异摘要',
  `content`        MEDIUMTEXT NOT NULL COMMENT '定制版正文（Markdown）',
  `created_at`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_resume` (`resume_id`),
  KEY `idx_application` (`application_id`)
) ENGINE=InnoDB COMMENT='LLM 定制简历版本';
