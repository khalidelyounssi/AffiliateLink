package com.affiliateLink.profile;

public interface ProfileApi {

    void requireActiveAdvertiser(Long advertiserId);

    void requireActivePublisher(Long publisherId);
}
