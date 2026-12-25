<%@ page session="false" %><%@ page isELIgnored="false" %> 
<%@ page import="de.fiz_karlsruhe.service.ConfigurationService" %>

<tr class="valign-top">
<td class="divider-line"></td>
</tr>
<tr class="valign-top">
<td >
<a href="http://www.oclc.org/research/software/oai/cat.shtm"><img border="0" src="oaicat_icon.gif" alt="OAICat - An OAI-PMH v2 Repository Framework" width="90" height="45" /></a> &#160;&#160;&#160;&#160; <a href="https://www.openarchives.org">Open Archives Initiative</a>
&#160;&#160;&#160;&#160;
<a href="${ConfigurationService.escapeHtml(ConfigurationService.getInstance().getBrandingImpressum())}">Impressum</a> | <a href="${ConfigurationService.escapeHtml(ConfigurationService.getInstance().getBrandingPrivacy())}">Datenschutz</a>
</td>
</tr>