/*
 Navicat Premium Dump SQL

 Source Server         : 即空间
 Source Server Type    : MySQL
 Source Server Version : 260700 (26.7.0)
 Source Host           : 192.168.1.99:3306
 Source Schema         : house

 Target Server Type    : MySQL
 Target Server Version : 260700 (26.7.0)
 File Encoding         : 65001

 Date: 06/12/2026 17:47:22
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for child_info
-- ----------------------------
DROP TABLE IF EXISTS `child_info`;
CREATE TABLE `child_info` (
                              `id` bigint NOT NULL AUTO_INCREMENT,
                              `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证/户籍号（一人一行）',
                              `child_category` varchar(24) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '儿童类别：孤儿/事实无人抚养儿童',
                              `parents_situation` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '父母认定情形',
                              `foster_type` varchar(24) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '抚育方式：集中供养/散居/机构代养',
                              `guardian_name` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '监护人',
                              `guardian_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '监护人电话',
                              `approval_date` date DEFAULT NULL COMMENT '认定日期',
                              `subsidy_standard` decimal(10,2) DEFAULT NULL COMMENT '基本生活补贴标准(元/月)',
                              `subsidy_status` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放状态：正常/停发/已成年退出',
                              `exit_date` date DEFAULT NULL COMMENT '退出日期',
                              `school_status` varchar(24) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '就读状态',
                              `remark` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                              `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
                              `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                              PRIMARY KEY (`id`),
                              UNIQUE KEY `id_card` (`id_card`)
) ENGINE=InnoDB AUTO_INCREMENT=5 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='儿童福利（孤儿/事实无人抚养）';

-- ----------------------------
-- Table structure for dibao_info
-- ----------------------------
DROP TABLE IF EXISTS `dibao_info`;
CREATE TABLE `dibao_info` (
                              `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                              `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号（关联household.id_card）',
                              `dibao_head_id_card` varchar(18) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保户主身份证（同户共用，归类唯一依据；可不同于户籍户主）',
                              `relation_to_head` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '与保障户主关系：本人/配偶/子女/父母/兄弟姐妹/祖父母/外祖父母/孙子女/其他',
                              `dibao_no` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保证编号',
                              `dibao_type` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保类别（农村低保/城市低保）',
                              `dibao_category` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保类型：整户保/单人保',
                              `approval_date` date DEFAULT NULL COMMENT '审批日期',
                              `end_date` date DEFAULT NULL COMMENT '停保日期',
                              `dibao_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT '正常' COMMENT '状态（正常/停保/审核中）',
                              `monthly_amount` decimal(12,2) DEFAULT '0.00' COMMENT '月发放金额（元）',
                              `annual_amount` decimal(12,2) DEFAULT '0.00' COMMENT '年发放总额（元）',
                              `household_size` int DEFAULT '1' COMMENT '家庭人口数',
                              `per_capita_income` decimal(12,2) DEFAULT '0.00' COMMENT '家庭人均收入（元/月）',
                              `bank_account` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放银行账号',
                              `bank_name` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '开户银行',
                              `payment_method` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放方式（银行代发/现金）',
                              `manage_dept` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '管理部门',
                              `worker_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '帮扶责任人',
                              `worker_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '责任人电话',
                              `address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '家庭住址',
                              `remark` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                              `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                              `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                              PRIMARY KEY (`id`),
                              UNIQUE KEY `uk_id_card` (`id_card`),
                              KEY `idx_id_card` (`id_card`),
                              KEY `idx_status` (`dibao_status`),
                              KEY `idx_type` (`dibao_type`),
                              KEY `idx_dibao_head` (`dibao_head_id_card`)
) ENGINE=InnoDB AUTO_INCREMENT=209 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='低保信息表';

-- ----------------------------
-- Table structure for dibao_info_bak_20261112b
-- ----------------------------
DROP TABLE IF EXISTS `dibao_info_bak_20261112b`;
CREATE TABLE `dibao_info_bak_20261112b` (
                                            `id` bigint NOT NULL DEFAULT '0' COMMENT '主键ID',
                                            `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号（关联household.id_card）',
                                            `dibao_head_id_card` varchar(18) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保户主身份证（同户共用，归类唯一依据；可不同于户籍户主）',
                                            `relation_to_head` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '与保障户主关系：本人/配偶/子女/父母/兄弟姐妹/祖父母/外祖父母/孙子女/其他',
                                            `dibao_no` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保证编号',
                                            `dibao_type` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保类别（农村低保/城市低保）',
                                            `dibao_category` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保类型：整户保/单人保',
                                            `approval_date` date DEFAULT NULL COMMENT '审批日期',
                                            `end_date` date DEFAULT NULL COMMENT '停保日期',
                                            `dibao_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT '正常' COMMENT '状态（正常/停保/审核中）',
                                            `monthly_amount` decimal(12,2) DEFAULT '0.00' COMMENT '月发放金额（元）',
                                            `annual_amount` decimal(12,2) DEFAULT '0.00' COMMENT '年发放总额（元）',
                                            `household_size` int DEFAULT '1' COMMENT '家庭人口数',
                                            `per_capita_income` decimal(12,2) DEFAULT '0.00' COMMENT '家庭人均收入（元/月）',
                                            `bank_account` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放银行账号',
                                            `bank_name` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '开户银行',
                                            `payment_method` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放方式（银行代发/现金）',
                                            `manage_dept` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '管理部门',
                                            `worker_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '帮扶责任人',
                                            `worker_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '责任人电话',
                                            `address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '家庭住址',
                                            `remark` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                            `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                            `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------
-- Table structure for dibao_info_copy1
-- ----------------------------
DROP TABLE IF EXISTS `dibao_info_copy1`;
CREATE TABLE `dibao_info_copy1` (
                                    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                    `id_card` varchar(18) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号（关联household.id_card）',
                                    `dibao_head_id_card` varchar(18) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保户主身份证（同户共用，归类唯一依据；可不同于户籍户主）',
                                    `relation_to_head` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '与保障户主关系：本人/配偶/子女/父母/兄弟姐妹/祖父母/外祖父母/孙子女/其他',
                                    `dibao_no` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保证编号',
                                    `dibao_type` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保类别（农村低保/城市低保）',
                                    `dibao_category` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保类型：整户保/单人保',
                                    `approval_date` date DEFAULT NULL COMMENT '审批日期',
                                    `end_date` date DEFAULT NULL COMMENT '停保日期',
                                    `dibao_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT '正常' COMMENT '状态（正常/停保/审核中）',
                                    `monthly_amount` decimal(12,2) DEFAULT '0.00' COMMENT '月发放金额（元）',
                                    `annual_amount` decimal(12,2) DEFAULT '0.00' COMMENT '年发放总额（元）',
                                    `household_size` int DEFAULT '1' COMMENT '家庭人口数',
                                    `per_capita_income` decimal(12,2) DEFAULT '0.00' COMMENT '家庭人均收入（元/月）',
                                    `bank_account` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放银行账号',
                                    `bank_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '开户银行',
                                    `payment_method` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放方式（银行代发/现金）',
                                    `manage_dept` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '管理部门',
                                    `worker_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '帮扶责任人',
                                    `worker_phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '责任人电话',
                                    `address` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '家庭住址',
                                    `remark` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                    `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                    `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                    PRIMARY KEY (`id`),
                                    UNIQUE KEY `uk_id_card` (`id_card`),
                                    KEY `idx_id_card` (`id_card`),
                                    KEY `idx_status` (`dibao_status`),
                                    KEY `idx_type` (`dibao_type`),
                                    KEY `idx_dibao_head` (`dibao_head_id_card`)
) ENGINE=InnoDB AUTO_INCREMENT=209 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='低保信息表';

-- ----------------------------
-- Table structure for dibao_info_copy2
-- ----------------------------
DROP TABLE IF EXISTS `dibao_info_copy2`;
CREATE TABLE `dibao_info_copy2` (
                                    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                    `id_card` varchar(18) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号（关联household.id_card）',
                                    `dibao_head_id_card` varchar(18) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保户主身份证（同户共用，归类唯一依据；可不同于户籍户主）',
                                    `relation_to_head` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '与保障户主关系：本人/配偶/子女/父母/兄弟姐妹/祖父母/外祖父母/孙子女/其他',
                                    `dibao_no` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保证编号',
                                    `dibao_type` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保类别（农村低保/城市低保）',
                                    `dibao_category` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '低保类型：整户保/单人保',
                                    `approval_date` date DEFAULT NULL COMMENT '审批日期',
                                    `end_date` date DEFAULT NULL COMMENT '停保日期',
                                    `dibao_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT '正常' COMMENT '状态（正常/停保/审核中）',
                                    `monthly_amount` decimal(12,2) DEFAULT '0.00' COMMENT '月发放金额（元）',
                                    `annual_amount` decimal(12,2) DEFAULT '0.00' COMMENT '年发放总额（元）',
                                    `household_size` int DEFAULT '1' COMMENT '家庭人口数',
                                    `per_capita_income` decimal(12,2) DEFAULT '0.00' COMMENT '家庭人均收入（元/月）',
                                    `bank_account` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放银行账号',
                                    `bank_name` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '开户银行',
                                    `payment_method` varchar(30) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放方式（银行代发/现金）',
                                    `manage_dept` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '管理部门',
                                    `worker_name` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '帮扶责任人',
                                    `worker_phone` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '责任人电话',
                                    `address` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '家庭住址',
                                    `remark` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                    `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                    `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                    PRIMARY KEY (`id`),
                                    UNIQUE KEY `uk_id_card` (`id_card`),
                                    KEY `idx_id_card` (`id_card`),
                                    KEY `idx_status` (`dibao_status`),
                                    KEY `idx_type` (`dibao_type`),
                                    KEY `idx_dibao_head` (`dibao_head_id_card`)
) ENGINE=InnoDB AUTO_INCREMENT=209 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='低保信息表';

-- ----------------------------
-- Table structure for disability_info
-- ----------------------------
DROP TABLE IF EXISTS `disability_info`;
CREATE TABLE `disability_info` (
                                   `id` bigint NOT NULL AUTO_INCREMENT,
                                   `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号（一人一行）',
                                   `disability_no` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '残疾证号',
                                   `disability_category` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '残疾类别',
                                   `disability_level` varchar(8) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '残疾等级：一/二/三/四级',
                                   `certificate_date` date DEFAULT NULL COMMENT '发证日期',
                                   `validity_end` date DEFAULT NULL COMMENT '证件有效期止',
                                   `certify_status` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '持证状态：有效/注销/吊销/到期',
                                   `remark` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                   `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
                                   `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                                   PRIMARY KEY (`id`),
                                   UNIQUE KEY `id_card` (`id_card`)
) ENGINE=InnoDB AUTO_INCREMENT=115 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='持证残疾人名单（应享权威库）';

-- ----------------------------
-- Table structure for employment_info
-- ----------------------------
DROP TABLE IF EXISTS `employment_info`;
CREATE TABLE `employment_info` (
                                   `id` bigint NOT NULL AUTO_INCREMENT,
                                   `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号，关联 household',
                                   `employment_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '就业状态',
                                   `unemployed_reason` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '未就业原因',
                                   `work_type` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '就业方式：本地就业/外出务工',
                                   `work_area` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '就业区域：本地就业/外出务工',
                                   `industry` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '行业',
                                   `employer` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '工作单位',
                                   `occupation` varchar(60) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '职业岗位',
                                   `region` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '就业地点(省市县，/ 分隔)',
                                   `start_date` date DEFAULT NULL COMMENT '从事起始',
                                   `end_date` date DEFAULT NULL COMMENT '离岗结束',
                                   `monthly_income` decimal(10,2) DEFAULT NULL COMMENT '月收入(元)',
                                   `social_security` tinyint DEFAULT '0' COMMENT '是否缴纳社保：1是0否',
                                   `remark` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
                                   `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
                                   `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                                   PRIMARY KEY (`id`),
                                   UNIQUE KEY `uk_employment_card` (`id_card`)
) ENGINE=InnoDB AUTO_INCREMENT=344 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------
-- Table structure for family_relation
-- ----------------------------
DROP TABLE IF EXISTS `family_relation`;
CREATE TABLE `family_relation` (
                                   `id` bigint NOT NULL AUTO_INCREMENT,
                                   `a_id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '本人身份证',
                                   `b_id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '关联人身份证',
                                   `rel` varchar(20) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT 'b 是 a 的谁：配偶/子女/父母/兄弟姐妹/祖孙/其他',
                                   `remark` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL,
                                   `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
                                   PRIMARY KEY (`id`),
                                   UNIQUE KEY `uk_pair` (`a_id_card`,`b_id_card`),
                                   KEY `idx_b` (`b_id_card`)
) ENGINE=InnoDB AUTO_INCREMENT=74 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='跨户家庭关系关联（不受户号限制）';

-- ----------------------------
-- Table structure for financial_info
-- ----------------------------
DROP TABLE IF EXISTS `financial_info`;
CREATE TABLE `financial_info` (
                                  `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                  `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号',
                                  `bank_name` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '银行名称',
                                  `bank_account` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '银行账号（存折号/银行卡号）',
                                  `account_type` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '账户类型（存折/银行卡/社保卡）',
                                  `account_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '账户状态（正常/冻结/注销）',
                                  `balance` decimal(12,2) DEFAULT NULL COMMENT '账户余额',
                                  `monthly_income` decimal(10,2) DEFAULT NULL COMMENT '月收入（如养老金、低保金）',
                                  `monthly_expense` decimal(10,2) DEFAULT NULL COMMENT '月支出',
                                  `open_date` date DEFAULT NULL COMMENT '开户日期',
                                  `open_branch` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '开户支行',
                                  `card_type` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '卡类型（借记卡/信用卡/存折）',
                                  `subsidy_type` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '补贴类型（低保金/养老金/其他）',
                                  `subsidy_amount` decimal(10,2) DEFAULT NULL COMMENT '补贴金额',
                                  `subsidy_date` date DEFAULT NULL COMMENT '补贴发放日期',
                                  `remark` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                  PRIMARY KEY (`id`),
                                  UNIQUE KEY `uk_id_card_bank` (`id_card`,`bank_account`),
                                  KEY `idx_id_card` (`id_card`),
                                  KEY `idx_bank_name` (`bank_name`),
                                  KEY `idx_account_type` (`account_type`)
) ENGINE=InnoDB AUTO_INCREMENT=430 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='金融信息表';

-- ----------------------------
-- Table structure for gaoling_info
-- ----------------------------
DROP TABLE IF EXISTS `gaoling_info`;
CREATE TABLE `gaoling_info` (
                                `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号（关联household.id_card）',
                                `age_category` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '年龄段（80-89岁/90-99岁/100岁以上）',
                                `birth_date` date DEFAULT NULL COMMENT '出生日期',
                                `age` int DEFAULT NULL COMMENT '当前年龄',
                                `approval_date` date DEFAULT NULL COMMENT '审批日期',
                                `end_date` date DEFAULT NULL COMMENT '停发日期',
                                `gaoling_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT '正常' COMMENT '状态（正常/停发/审核中）',
                                `monthly_amount` decimal(12,2) DEFAULT '0.00' COMMENT '月补贴金额（元）',
                                `bank_account` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放银行账号',
                                `bank_name` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '开户银行',
                                `payment_cycle` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放周期（月发/季发/年发）',
                                `address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '家庭住址',
                                `contact_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '联系电话',
                                `health_status` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '健康状况（良好/一般/较差）',
                                `living_status` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '居住状态（独居/与子女同住/养老院）',
                                `remark` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                PRIMARY KEY (`id`),
                                UNIQUE KEY `uk_id_card` (`id_card`),
                                KEY `idx_id_card` (`id_card`),
                                KEY `idx_status` (`gaoling_status`),
                                KEY `idx_category` (`age_category`)
) ENGINE=InnoDB AUTO_INCREMENT=95 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='高龄补贴信息表';

-- ----------------------------
-- Table structure for household
-- ----------------------------
DROP TABLE IF EXISTS `household`;
CREATE TABLE `household` (
                             `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                             `household_no` varchar(50) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '户号',
                             `name` varchar(100) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '姓名',
                             `relation` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '关系',
                             `gender` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '性别',
                             `age` int DEFAULT '0' COMMENT '年龄',
                             `group_name` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '组别',
                             `region` varchar(128) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '省市县（/ 分隔，仅回显用）',
                             `town` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '街道/镇/乡',
                             `detail` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '详细地址（村组/门牌）',
                             `phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '手机号码',
                             `id_card` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '身份证号',
                             `status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT '正常' COMMENT '状态',
                             `remark` text COLLATE utf8mb4_unicode_ci COMMENT '备注',
                             `death_date` date DEFAULT NULL COMMENT '死亡日期',
                             `insurance_type` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '参保类型',
                             `is_dibao` tinyint(1) DEFAULT '0' COMMENT '是否低保',
                             `is_dibian` tinyint(1) DEFAULT '0' COMMENT '是否低边',
                             `is_tekun` tinyint(1) DEFAULT '0' COMMENT '是否特困',
                             `is_zhongcan` tinyint(1) DEFAULT '0' COMMENT '是否重残',
                             `is_tuiyiren` tinyint(1) DEFAULT '0' COMMENT '是否退役军人',
                             `is_dangyuan` tinyint(1) DEFAULT '0' COMMENT '是否党员',
                             `is_tuopinhu` tinyint(1) DEFAULT '0' COMMENT '是否脱贫户',
                             `is_jiancehu` tinyint(1) DEFAULT '0' COMMENT '是否监测户',
                             `is_gaoling` tinyint(1) DEFAULT '0' COMMENT '是否高龄补贴',
                             `is_yanglao` tinyint(1) DEFAULT '0' COMMENT '是否养老待遇',
                             `is_huli` tinyint(1) DEFAULT '0' COMMENT '是否护理补贴',
                             `is_shenghuo` tinyint(1) DEFAULT '0' COMMENT '是否生活补贴',
                             `is_guer` tinyint DEFAULT '0' COMMENT '是否孤儿（0否1是）',
                             `is_wfry` tinyint DEFAULT '0' COMMENT '是否事实无人抚养儿童（0否1是）',
                             `roles` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT '' COMMENT '身份标签(逗号分隔)',
                             `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                             `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                             `full_address` varchar(512) COLLATE utf8mb4_unicode_ci GENERATED ALWAYS AS (concat_ws(_utf8mb4'',replace(ifnull(`region`,_utf8mb4''),_utf8mb4'/',_utf8mb4''),ifnull(`town`,_utf8mb4''),ifnull(`detail`,_utf8mb4''))) VIRTUAL COMMENT '完整地址（派生，只读）',
                             `is_college` tinyint DEFAULT '0' COMMENT '是否大学生(在读)：0否1是',
                             `is_employed` tinyint DEFAULT '0' COMMENT '已就业',
                             PRIMARY KEY (`id`),
                             KEY `idx_household_no` (`household_no`),
                             KEY `idx_name` (`name`),
                             KEY `idx_id_card` (`id_card`),
                             KEY `idx_group_name` (`group_name`),
                             KEY `idx_status` (`status`),
                             KEY `idx_roles` (`is_dibao`,`is_dibian`,`is_tekun`,`is_zhongcan`,`is_tuiyiren`,`is_dangyuan`,`is_tuopinhu`,`is_jiancehu`,`is_gaoling`,`is_yanglao`,`is_huli`,`is_shenghuo`)
) ENGINE=InnoDB AUTO_INCREMENT=3681 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='住户信息表';

-- ----------------------------
-- Table structure for medical_insurance
-- ----------------------------
DROP TABLE IF EXISTS `medical_insurance`;
CREATE TABLE `medical_insurance` (
                                     `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                     `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号',
                                     `insurance_year` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保年度（如：2024年度）',
                                     `insurance_date` date DEFAULT NULL COMMENT '参保日期',
                                     `insurance_type` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '医保类型（职工医保/居民医保/新农合）',
                                     `insurance_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保状态（正常参保/暂停参保/已注销）',
                                     `payment_amount` decimal(10,2) DEFAULT NULL COMMENT '缴费金额（年缴费）',
                                     `payment_years` int DEFAULT NULL COMMENT '已缴费年限',
                                     `insurance_address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保地址',
                                     `insurance_company` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保单位（职工医保适用）',
                                     `annual_limit` decimal(12,2) DEFAULT NULL COMMENT '年度报销限额',
                                     `has_serious_illness` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '是否有大病保险（是/否）',
                                     `subsidy_amount` decimal(10,2) DEFAULT NULL COMMENT '政府补贴金额',
                                     `remark` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                     `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                     `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                     PRIMARY KEY (`id`),
                                     UNIQUE KEY `uk_card_year` (`id_card`,`insurance_year`),
                                     KEY `idx_id_card` (`id_card`),
                                     KEY `idx_insurance_year` (`insurance_year`),
                                     KEY `idx_insurance_type` (`insurance_type`),
                                     KEY `idx_year` (`insurance_year`),
                                     KEY `idx_year_status` (`insurance_year`,`insurance_status`)
) ENGINE=InnoDB AUTO_INCREMENT=4708 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='医保信息表';

-- ----------------------------
-- Table structure for pension_fix_20261119
-- ----------------------------
DROP TABLE IF EXISTS `pension_fix_20261119`;
CREATE TABLE `pension_fix_20261119` (
                                        `id` bigint NOT NULL DEFAULT '0' COMMENT '主键ID',
                                        `base_value` decimal(12,2) DEFAULT NULL COMMENT '个人金额（个人账户养老金）',
                                        PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------
-- Table structure for pension_insurance
-- ----------------------------
DROP TABLE IF EXISTS `pension_insurance`;
CREATE TABLE `pension_insurance` (
                                     `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                                     `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号',
                                     `insurance_year` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保年度',
                                     `insurance_type` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '养老保险类型（城镇职工/城乡居民）',
                                     `insurance_no` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '社保卡号',
                                     `insurance_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保状态（正常缴费/已退休/暂停缴费）',
                                     `payment_amount` decimal(10,2) DEFAULT NULL COMMENT '缴费金额（年缴费）',
                                     `payment_years` int DEFAULT NULL COMMENT '已缴费年限',
                                     `total_payment` decimal(12,2) DEFAULT NULL COMMENT '累计缴费金额',
                                     `basic_amount` decimal(12,2) DEFAULT NULL COMMENT '基本金额（基础养老金）',
                                     `personal_amount` decimal(12,2) DEFAULT NULL COMMENT '个人金额（个人账户养老金）',
                                     `monthly_amount` decimal(10,2) DEFAULT NULL COMMENT '月领取金额（养老金）',
                                     `start_date` date DEFAULT NULL COMMENT '领取开始日期',
                                     `receive_years` int DEFAULT NULL COMMENT '已领取年限',
                                     `insurance_address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保地址',
                                     `insurance_company` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保单位（职工养老保险适用）',
                                     `personal_account` decimal(12,2) DEFAULT NULL COMMENT '个人账户余额',
                                     `base_payment` decimal(10,2) DEFAULT NULL COMMENT '缴费基数',
                                     `is_poverty` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '是否贫困户',
                                     `is_low_income` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '是否低保户',
                                     `subsidy_amount` decimal(10,2) DEFAULT NULL COMMENT '政府补贴金额',
                                     `remark` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                     `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                     `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                     `verify_outside` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '外地参保核查（手工标记）：未参保/已参保',
                                     `verify_card` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '社保卡核查（手工标记）：正常/异常/未办理',
                                     `verify_time` datetime DEFAULT NULL COMMENT '最近一次手工核查标记时间',
                                     `basic_effective_month` varchar(7) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '基础养老金适用标准的生效年月，如 2027-01',
                                     `account_principal` decimal(12,2) DEFAULT NULL COMMENT '个人账户本金（个人缴费+政府补贴+集体补助入账）',
                                     `account_interest` decimal(12,2) DEFAULT NULL COMMENT '个人账户利息',
                                     `has_medical` tinyint(1) DEFAULT '0' COMMENT '职工待遇是否享受医保：1=是 0=否',
                                     PRIMARY KEY (`id`),
                                     UNIQUE KEY `uk_id_card` (`id_card`),
                                     KEY `idx_id_card` (`id_card`),
                                     KEY `idx_insurance_year` (`insurance_year`),
                                     KEY `idx_insurance_type` (`insurance_type`)
) ENGINE=InnoDB AUTO_INCREMENT=664 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='养老保险信息表';

-- ----------------------------
-- Table structure for pension_insurance_bak_20261119
-- ----------------------------
DROP TABLE IF EXISTS `pension_insurance_bak_20261119`;
CREATE TABLE `pension_insurance_bak_20261119` (
                                                  `id` bigint NOT NULL DEFAULT '0' COMMENT '主键ID',
                                                  `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号',
                                                  `insurance_year` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保年度',
                                                  `insurance_type` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '养老保险类型（城镇职工/城乡居民）',
                                                  `insurance_no` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '社保卡号',
                                                  `insurance_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保状态（正常缴费/已退休/暂停缴费）',
                                                  `payment_amount` decimal(10,2) DEFAULT NULL COMMENT '缴费金额（年缴费）',
                                                  `payment_years` int DEFAULT NULL COMMENT '已缴费年限',
                                                  `total_payment` decimal(12,2) DEFAULT NULL COMMENT '累计缴费金额',
                                                  `basic_amount` decimal(12,2) DEFAULT NULL COMMENT '基本金额（基础养老金）',
                                                  `personal_amount` decimal(12,2) DEFAULT NULL COMMENT '个人金额（个人账户养老金）',
                                                  `monthly_amount` decimal(10,2) DEFAULT NULL COMMENT '月领取金额（养老金）',
                                                  `start_date` date DEFAULT NULL COMMENT '领取开始日期',
                                                  `receive_years` int DEFAULT NULL COMMENT '已领取年限',
                                                  `insurance_address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保地址',
                                                  `insurance_company` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '参保单位（职工养老保险适用）',
                                                  `personal_account` decimal(12,2) DEFAULT NULL COMMENT '个人账户余额',
                                                  `base_payment` decimal(10,2) DEFAULT NULL COMMENT '缴费基数',
                                                  `is_poverty` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '是否贫困户',
                                                  `is_low_income` varchar(10) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '是否低保户',
                                                  `subsidy_amount` decimal(10,2) DEFAULT NULL COMMENT '政府补贴金额',
                                                  `remark` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                                  `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                                                  `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                                                  `verify_outside` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '外地参保核查（手工标记）：未参保/已参保',
                                                  `verify_card` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '社保卡核查（手工标记）：正常/异常/未办理',
                                                  `verify_time` datetime DEFAULT NULL COMMENT '最近一次手工核查标记时间',
                                                  `basic_effective_month` varchar(7) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '基础养老金适用标准的生效年月，如 2027-01',
                                                  `account_principal` decimal(12,2) DEFAULT NULL COMMENT '个人账户本金（个人缴费+政府补贴+集体补助入账）',
                                                  `account_interest` decimal(12,2) DEFAULT NULL COMMENT '个人账户利息'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------
-- Table structure for pension_swap_fix
-- ----------------------------
DROP TABLE IF EXISTS `pension_swap_fix`;
CREATE TABLE `pension_swap_fix` (
                                    `id` bigint NOT NULL DEFAULT '0' COMMENT '主键ID',
                                    `old_basic` decimal(12,2) DEFAULT NULL COMMENT '基本金额（基础养老金）',
                                    `old_personal` decimal(12,2) DEFAULT NULL COMMENT '个人金额（个人账户养老金）',
                                    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------
-- Table structure for proof_record
-- ----------------------------
DROP TABLE IF EXISTS `proof_record`;
CREATE TABLE `proof_record` (
                                `id` bigint NOT NULL AUTO_INCREMENT,
                                `proof_no` varchar(30) DEFAULT NULL COMMENT '证明编号 ZF+日期+4位序号',
                                `proof_type` varchar(20) DEFAULT NULL COMMENT '证明类型key',
                                `person_name` varchar(50) DEFAULT NULL COMMENT '被证明人姓名',
                                `id_card` varchar(20) DEFAULT NULL COMMENT '身份证号',
                                `person_group` varchar(100) DEFAULT '' COMMENT '组别',
                                `content` text COMMENT '证明正文',
                                `unit` varchar(100) DEFAULT NULL COMMENT '开具单位',
                                `issue_date` varchar(20) DEFAULT NULL COMMENT '开具日期',
                                `operator` varchar(50) DEFAULT NULL COMMENT '开具人',
                                `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
                                `style_json` text COMMENT '样式配置JSON',
                                PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='证明开具记录';

-- ----------------------------
-- Table structure for proof_template
-- ----------------------------
DROP TABLE IF EXISTS `proof_template`;
CREATE TABLE `proof_template` (
                                  `id` bigint NOT NULL AUTO_INCREMENT,
                                  `name` varchar(100) DEFAULT NULL COMMENT '模板名称',
                                  `proof_type` varchar(20) DEFAULT NULL COMMENT '关联证明类型',
                                  `type_label` varchar(100) DEFAULT '' COMMENT '类型中文名',
                                  `body` text COMMENT '正文模板，支持 {姓名} {身份证} {性别} {组别} 占位符',
                                  `sort_order` int DEFAULT '0',
                                  `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
                                  `unit` varchar(100) DEFAULT NULL COMMENT '默认开具单位',
                                  PRIMARY KEY (`id`)
) ENGINE=InnoDB AUTO_INCREMENT=6 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='证明模板';

-- ----------------------------
-- Table structure for student_info
-- ----------------------------
DROP TABLE IF EXISTS `student_info`;
CREATE TABLE `student_info` (
                                `id` bigint NOT NULL AUTO_INCREMENT,
                                `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号，关联 household',
                                `region` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '所在地区(省市县，/ 分隔) ',
                                `school` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '所在学校',
                                `major` varchar(120) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '专业',
                                `edu_level` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '学历层次：专科/本科/研究生',
                                `enroll_year` varchar(8) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '入学年份',
                                `study_length` int DEFAULT '4' COMMENT '学制(年)',
                                `study_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '在读状态：在读/毕业/休学/退学',
                                `graduate_year` varchar(8) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '毕业年份',
                                `remark` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
                                `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                                PRIMARY KEY (`id`),
                                UNIQUE KEY `uk_card_stage` (`id_card`,`edu_level`,`enroll_year`)
) ENGINE=InnoDB AUTO_INCREMENT=206 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------
-- Table structure for subsidy_info
-- ----------------------------
DROP TABLE IF EXISTS `subsidy_info`;
CREATE TABLE `subsidy_info` (
                                `id` bigint NOT NULL AUTO_INCREMENT,
                                `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号（一人一行）',
                                `disability_no` varchar(32) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '残疾证号',
                                `disability_category` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '残疾类别',
                                `disability_level` varchar(8) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '残疾等级',
                                `living_amount` decimal(10,2) DEFAULT NULL COMMENT '生活补贴标准(元/月)',
                                `living_status` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '生活补贴状态：正常/停发',
                                `living_approval_date` date DEFAULT NULL COMMENT '生活补贴审批日期',
                                `living_end_date` date DEFAULT NULL COMMENT '生活补贴停发日期',
                                `nursing_amount` decimal(10,2) DEFAULT NULL COMMENT '护理补贴标准(元/月)',
                                `nursing_status` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '护理补贴状态：正常/停发',
                                `nursing_approval_date` date DEFAULT NULL COMMENT '护理补贴审批日期',
                                `nursing_end_date` date DEFAULT NULL COMMENT '护理补贴停发日期',
                                `bank_account` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '银行账号',
                                `bank_name` varchar(64) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '开户银行',
                                `payment_cycle` varchar(16) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放周期',
                                `remark` varchar(255) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                                `create_time` datetime DEFAULT CURRENT_TIMESTAMP,
                                `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                                PRIMARY KEY (`id`),
                                UNIQUE KEY `id_card` (`id_card`)
) ENGINE=InnoDB AUTO_INCREMENT=62 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='残疾人两项补贴台账';

-- ----------------------------
-- Table structure for sys_access_log
-- ----------------------------
DROP TABLE IF EXISTS `sys_access_log`;
CREATE TABLE `sys_access_log` (
                                  `id` bigint NOT NULL AUTO_INCREMENT,
                                  `event` varchar(16) NOT NULL COMMENT 'LOGIN_OK/LOGIN_FAIL/LOGOUT/WRITE/EXPORT',
                                  `username` varchar(64) DEFAULT NULL,
                                  `ip` varchar(64) DEFAULT NULL,
                                  `user_agent` varchar(255) DEFAULT NULL,
                                  `detail` varchar(255) DEFAULT NULL COMMENT 'METHOD+path / 备注',
                                  `http_status` int DEFAULT NULL,
                                  `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                  PRIMARY KEY (`id`),
                                  KEY `idx_time` (`create_time`),
                                  KEY `idx_event` (`event`),
                                  KEY `idx_user` (`username`),
                                  KEY `idx_ip` (`ip`)
) ENGINE=InnoDB AUTO_INCREMENT=843 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='访问/登录审计';

-- ----------------------------
-- Table structure for sys_user
-- ----------------------------
DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
                            `id` bigint NOT NULL AUTO_INCREMENT,
                            `username` varchar(50) NOT NULL COMMENT '登录名',
                            `password` varchar(100) NOT NULL COMMENT 'BCrypt 哈希，禁止明文',
                            `real_name` varchar(50) DEFAULT NULL COMMENT '姓名',
                            `role` varchar(20) NOT NULL DEFAULT 'USER' COMMENT 'ADMIN/USER',
                            `perms` varchar(255) DEFAULT NULL COMMENT '操作权限点逗号串；ADMIN 忽略此列；NULL=按默认基线',
                            `enabled` tinyint NOT NULL DEFAULT '1' COMMENT '1启用 0停用',
                            `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP,
                            `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                            PRIMARY KEY (`id`),
                            UNIQUE KEY `username` (`username`)
) ENGINE=InnoDB AUTO_INCREMENT=4 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户';

-- ----------------------------
-- Table structure for tekun_info
-- ----------------------------
DROP TABLE IF EXISTS `tekun_info`;
CREATE TABLE `tekun_info` (
                              `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键ID',
                              `id_card` varchar(18) COLLATE utf8mb4_unicode_ci NOT NULL COMMENT '身份证号（关联household.id_card）',
                              `tekun_type` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '特困类别（特困集中供养/特困分散供养）',
                              `care_level` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '照料护理等级（全护理/半护理/全自理）',
                              `approval_date` date DEFAULT NULL COMMENT '审批日期',
                              `end_date` date DEFAULT NULL COMMENT '停保日期',
                              `tekun_status` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT '正常' COMMENT '状态（正常/停保/审核中）',
                              `monthly_amount` decimal(12,2) DEFAULT '0.00' COMMENT '月供养金（元）',
                              `care_amount` decimal(12,2) DEFAULT '0.00' COMMENT '月护理补贴（元）',
                              `annual_total` decimal(12,2) DEFAULT '0.00' COMMENT '年供养总额（元）',
                              `bank_account` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放银行账号',
                              `bank_name` varchar(100) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '开户银行',
                              `payment_method` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '发放方式（银行代发/现金）',
                              `guardian_name` varchar(50) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '监护人姓名',
                              `guardian_phone` varchar(20) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '监护人电话',
                              `guardian_relation` varchar(30) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '与监护人关系',
                              `address` varchar(200) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '家庭住址',
                              `remark` varchar(500) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '备注',
                              `create_time` datetime DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
                              `update_time` datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
                              PRIMARY KEY (`id`),
                              UNIQUE KEY `uk_id_card` (`id_card`),
                              KEY `idx_id_card` (`id_card`),
                              KEY `idx_status` (`tekun_status`),
                              KEY `idx_type` (`tekun_type`)
) ENGINE=InnoDB AUTO_INCREMENT=30 DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='特困信息表';

SET FOREIGN_KEY_CHECKS = 1;
