-- Content governance – MS SQL Server schema of the issue store. Hibernate validates it and never changes it.

create table jahia_content_governance_resource (
    id bigint identity not null,
    main_resource_uuid varchar(36) not null,
    lang varchar(32) not null,
    primary key (id)
);

create unique index idx_jahia_content_governance_resource_uq on jahia_content_governance_resource(main_resource_uuid, lang);

create table jahia_content_governance_audit (
    id bigint identity not null,
    site_key varchar(255) not null,
    main_resource_uuid varchar(36) not null,
    lang varchar(32) not null,
    origin varchar(16) not null,
    user_name varchar(255) not null,
    audit_id varchar(64) not null,
    started_at datetime2 not null,
    failed_groups varchar(MAX) not null,
    primary key (id)
);

create index idx_jahia_content_governance_audit_mr on jahia_content_governance_audit(main_resource_uuid, lang);

create table jahia_content_governance_issue (
    id bigint identity not null,
    audit_row_id bigint not null,
    main_resource_uuid varchar(36) not null,
    lang varchar(32) not null,
    group_uuid varchar(36) not null,
    check_id varchar(255) not null,
    node_uuid varchar(255),
    target_property varchar(255),
    target_lang varchar(32),
    target_extra varchar(MAX) not null,
    issue_data varchar(MAX) not null,
    measure_value bigint,
    primary key (id),
    constraint fk_jahia_content_governance_issue foreign key (audit_row_id)
        references jahia_content_governance_audit(id)
);

create index idx_jahia_content_governance_issue_mr on jahia_content_governance_issue(main_resource_uuid, lang, group_uuid);
create index idx_jahia_content_governance_issue_group on jahia_content_governance_issue(group_uuid);
create index idx_jahia_content_governance_issue_audit on jahia_content_governance_issue(audit_row_id);

create table jahia_content_governance_running (
    id bigint identity not null,
    site_key varchar(255) not null,
    main_resource_uuid varchar(36) not null,
    lang varchar(32) not null,
    origin varchar(16) not null,
    user_name varchar(255) not null,
    audit_id varchar(64) not null,
    started_at datetime2 not null,
    expires_at datetime2 not null,
    primary key (id)
);

create unique index idx_jahia_content_governance_running_uq on jahia_content_governance_running(main_resource_uuid, lang, origin, audit_id);
