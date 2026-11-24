package com.liferay.portal.util;
import javax.portlet.PortletRequest;
import javax.servlet.http.HttpServletRequest;
public class PortalUtil {
 public static HttpServletRequest request;
 public static com.liferay.portal.model.User usuario;
 public static com.liferay.portal.model.User getUser(HttpServletRequest request) { return usuario; }
 public static HttpServletRequest getHttpServletRequest(PortletRequest ignored) { return request; }
}
