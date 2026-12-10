package com.carsale.erp.importpipeline.model;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.Table;
import javax.persistence.Transient;

@Setter
@Getter
@Entity
@Table(name = "grade_searches")
public class GradeSearch {

    @Id
    @Column(name = "chassis_no", length = 40, nullable = false)
    private String chassisNo;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String chassisNumber;

    @Transient
    private String make;

    @Transient
    private String model;

    @Transient
    private String engineCapacity;

    @Transient
    private String fuelType;

    @Transient
    private String exteriorColour;

    @Transient
    private String firstRegistration;

    @Transient
    private String seatingCapacity;

    @Transient
    private String lengthCm;

    @Transient
    private String widthCm;

    @Transient
    private String heightCm;

    @Transient
    private String grade;

    @Column()
    private String documentOriginalName;

    @Column(length = 120)
    private String documentStoredName;

    @Column(length = 80)
    private String documentContentType;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String ocrText;

}
