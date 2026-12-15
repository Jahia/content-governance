-- Content governance – MariaDB schema of the issue store. Hibernate validates it and never changes it.

create table jahia_content_governance_resource (
    id bigint not null auto_increment,
    main_resource_uuid varchar(36) not null,
    lang varchar(32) not null,
    primary key (id)
) ENGINE=InnoDB;

create unique index idx_jahia_content_governance_resource_uq on jahia_content_governance_resource(main_resource_uuid, lang);

create table jahia_content_governance_audit (
    id bigint not null auto_increment,
    site_key varchar(255) not null,
    main_resource_uuid varchar(36) not null,
    lang varchar(32) not null,
    origin varchar(16) not null,
    user_name varchar(255) not null,
    audit_id varchar(64) not null,
    started_at datetime(6) not null,
    failed_groups longtext not null,
    primary key (id)
) ENGINE=InnoDB;

create index idx_jahia_content_governance_audit_mr on jahia_content_governance_audit(main_resource_uuid, lang);

create table jahia_content_governance_issue (
    id bigint not null auto_increment,
    audit_row_id bigint not null,
    main_resource_uuid varchar(36) not null,
    lang varchar(32) not null,
    group_uuid varchar(36) not null,
    check_id varchar(255) not null,
    node_uuid varchar(255),
    target_property varchar(255),
    target_lang varchar(32),
    target_extra longtext not null,
    issue_data longtext not null,
    measure_value bigint,
    primary key (id),
    constraint fk_jahia_content_governance_issue foreign key (audit_row_id)
        references jahia_content_governance_audit(id)
) ENGINE=InnoDB;

create index idx_jahia_content_governance_issue_mr on jahia_content_governance_issue(main_resource_uuid, lang, group_uuid);
create index idx_jahia_content_governance_issue_group on jahia_content_governance_issue(group_uuid);
create index idx_jahia_content_governance_issue_audit on jahia_content_governance_issue(audit_row_id);

create table jahia_content_governance_running (
    id bigint not null auto_increment,
    site_key varchar(255) not null,
    main_resource_uuid varchar(36) not null,
    lang varchar(32) not null,
    origin varchar(16) not null,
    user_name varchar(255) not null,
    audit_id varchar(64) not null,
    started_at datetime(6) not null,
    expires_at datetime(6) not null,
    primary key (id)
) ENGINE=InnoDB;

create unique index idx_jahia_content_governance_running_uq on jahia_content_governance_running(main_resource_uuid, lang, origin, audit_id);
