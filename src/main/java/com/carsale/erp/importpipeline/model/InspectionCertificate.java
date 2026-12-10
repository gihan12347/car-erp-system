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
@Table(name = "inspection_certificates")
public class InspectionCertificate {

    @Id
    @Column(name = "chassis_no", length = 40, nullable = false)
    private String chassisNo;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String certificateNo;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String inspectionBranch;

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

    @Lob
    @Column(columnDefinition = "TEXT")
    private String chassisVin;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String engineNo;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String inspectedMileage;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String inspectionDate;

    @Lob
    @Column(columnDefinition = "TEXT")
    private String remarks;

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
