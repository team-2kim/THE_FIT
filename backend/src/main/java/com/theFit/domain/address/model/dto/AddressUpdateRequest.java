package com.theFit.domain.address.model.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
public class AddressUpdateRequest {

    private String addressName;
    private boolean addressNameProvided;

    private String recipientName;
    private boolean recipientNameProvided;

    private String recipientPhone;
    private boolean recipientPhoneProvided;

    private String postalCode;
    private boolean postalCodeProvided;

    private String address;
    private boolean addressProvided;

    private String addressDetail;
    private boolean addressDetailProvided;

    private Boolean isDefault;
    private boolean defaultProvided;

    @JsonSetter("addressName")
    public void setAddressName(String addressName) {
        this.addressName = addressName;
        this.addressNameProvided = true;
    }

    @JsonSetter("recipientName")
    public void setRecipientName(String recipientName) {
        this.recipientName = recipientName;
        this.recipientNameProvided = true;
    }

    @JsonSetter("recipientPhone")
    public void setRecipientPhone(String recipientPhone) {
        this.recipientPhone = recipientPhone;
        this.recipientPhoneProvided = true;
    }

    @JsonSetter("postalCode")
    public void setPostalCode(String postalCode) {
        this.postalCode = postalCode;
        this.postalCodeProvided = true;
    }

    @JsonSetter("address")
    public void setAddress(String address) {
        this.address = address;
        this.addressProvided = true;
    }

    @JsonSetter("addressDetail")
    public void setAddressDetail(String addressDetail) {
        this.addressDetail = addressDetail;
        this.addressDetailProvided = true;
    }

    @JsonSetter("isDefault")
    public void setIsDefault(Boolean isDefault) {
        this.isDefault = isDefault;
        this.defaultProvided = true;
    }

    public String getAddressName() { return addressName; }
    public String getRecipientName() { return recipientName; }
    public String getRecipientPhone() { return recipientPhone; }
    public String getPostalCode() { return postalCode; }
    public String getAddress() { return address; }
    public String getAddressDetail() { return addressDetail; }
    public Boolean getIsDefault() { return isDefault; }

    @JsonIgnore
    public boolean isAddressNameProvided() { return addressNameProvided; }
    @JsonIgnore
    public boolean isRecipientNameProvided() { return recipientNameProvided; }
    @JsonIgnore
    public boolean isRecipientPhoneProvided() { return recipientPhoneProvided; }
    @JsonIgnore
    public boolean isPostalCodeProvided() { return postalCodeProvided; }
    @JsonIgnore
    public boolean isAddressProvided() { return addressProvided; }
    @JsonIgnore
    public boolean isAddressDetailProvided() { return addressDetailProvided; }
    @JsonIgnore
    public boolean isDefaultProvided() { return defaultProvided; }
}
