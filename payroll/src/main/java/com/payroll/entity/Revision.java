package com.payroll.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.envers.RevisionEntity;
import org.hibernate.envers.RevisionNumber;
import org.hibernate.envers.RevisionTimestamp;

/**
 * One change recorded by Envers. Same table as the built-in DefaultRevisionEntity, whose generated
 * metamodel does not fit its mapping and logs error HHH015007 on every start.
 */
@Entity
@Table(name = "revinfo")
@RevisionEntity
@Getter
@Setter
public class Revision {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @RevisionNumber
    @Column(name = "rev")
    private int id;

    @RevisionTimestamp
    @Column(name = "revtstmp")
    private Long timestamp;
}
