package com.paylink.account.port;

import com.paylink.account.model.AccountProfile;

/** Integration boundary for account status and verification tier lookups. */
public interface AccountProfilePort {

  AccountProfile getProfile(Integer userId);
}
