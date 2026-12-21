/*
 * FILE: ExternalApiResponse.java
 * VAI TRÒ: Envelope hiện hành của Admin và Book (success, data).
 * User Service tiếp tục dùng UserApiResponse và messageCode riêng.
 */
package com.library.borrow_service.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ExternalApiResponse<T>(Boolean success, T data) {}
