<%@ page session="false" contentType="text/plain; charset=UTF-8" %><%--
  The error page of every error status. It shows the status and the text the application gave
  to sendError. For an exception nobody caught it shows the status only: the message of an
  exception may name paths or classes, and it is in the log.
--%><%
  Object status = request.getAttribute("jakarta.servlet.error.status_code");
  Object message = request.getAttribute("jakarta.servlet.error.message");
  boolean uncaught = request.getAttribute("jakarta.servlet.error.exception") != null;
  out.print(status == null ? "Error" : "Error " + status);
  if (!uncaught && message != null && !message.toString().isEmpty()) {
    out.print(": " + message);
  }
%>
