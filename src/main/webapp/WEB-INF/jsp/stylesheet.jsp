<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE xml>

<%@ page session="false" %><%@ page isELIgnored="false" %> 
<%@ page import="de.fiz_karlsruhe.service.ConfigurationService" %>

<!-- New Namespace -->
<xsl:stylesheet version="1.0" xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                              xmlns:oai="http://www.openarchives.org/OAI/2.0/"
                              xmlns:oai_id="http://www.openarchives.org/OAI/2.0/oai-identifier"
                              xmlns:oai_branding="http://www.openarchives.org/OAI/2.0/branding/"
                              xmlns:oai_dc="http://www.openarchives.org/OAI/2.0/oai_dc/"
                              xmlns:oai_etdms="http://www.ndltd.org/standards/metadata/etdms/1.0/"
                              xmlns:dc="http://purl.org/dc/elements/1.1/"
                              xmlns:toolkit="http://oai.dlib.vt.edu/OAI/metadata/toolkit">
  <xsl:output method="html" version="4.0"/>
  <xsl:strip-space elements="*"/>

  <xsl:template match="/oai:OAI-PMH">
    <html lang="en">
      <head>
        <title><xsl:value-of select="oai:request/@verb"/> Response OAI-Provider</title>
        <style type="text/css">
          <xsl:comment>
            body {
                color:${ConfigurationService.getInstance().getBrandingFontColor()};
                font-family:${ConfigurationService.getInstance().getBrandingFontFamily()};
            }
            a { text-decoration: none; }
            a:visited {
              color: ${ConfigurationService.getInstance().getBrandingFontColor()};
            }
            .divider {
                COLOR: ${ConfigurationService.getInstance().getBrandingFontColor()};
            }
            .nospace {
                MARGIN-TOP: 0px; MARGIN-BOTTOM: 0px
            }
            .valign-top { vertical-align: top; }
            .layout-outer { width: 100%; border-spacing: 20px; }
            .layout-outer td { padding: 0; }
            .layout-inner { width: 100%; border-spacing: 0; }
            .layout-inner td { padding: 4px; }
            .layout-sp2 { width: 100%; border-spacing: 2px; }
            .layout-sp2 td { padding: 0; }
            .layout-sp4 { width: 100%; border-spacing: 4px; }
            .layout-sp4 td { padding: 0; }
            .layout-plain { width: 100%; border-spacing: 0; }
            .layout-plain td { padding: 0; }
            .label-cell { width: 150px; }
            .label-cell-200 { width: 200px; }
            .bg-light { background-color: #eeeeee; }
          </xsl:comment>
        </style>
          <script src="js/vendor/jquery-3.7.1/jquery-3.7.1.min.js"></script>
          <script src="js/vendor/autosize/autosize.min.js"></script>
          <script src="js/fiz-oai-provider.js"></script>
      </head>
      <body leftmargin="0" topmargin="0">
        <table border="0" class="layout-outer" role="presentation" aria-label="Page layout">

          <jsp:include page="/WEB-INF/jsp/header.jsp"></jsp:include>

          <tr class="valign-top">
            <td style="background-color: ${ConfigurationService.getInstance().getBrandingColor()};">
              <table border="0" class="layout-inner" role="presentation" aria-label="Response summary">
                <xsl:apply-templates select="oai:responseDate|oai:request"/>
              </table>
            </td>
          </tr>
          <tr class="valign-top">
            <td><xsl:apply-templates select="oai:Identify|oai:GetRecord|oai:ListIdentifiers|oai:ListMetadataFormats|oai:ListRecords|oai:ListSets|oai:error"/></td>
          </tr>
          
          <jsp:include page="/WEB-INF/jsp/footer.jsp"></jsp:include>
          
        </table>
      </body>
    </html>
  </xsl:template>

  <xsl:template match="oai:Identify|oai:GetRecord">
    <h2><xsl:value-of select="name()"/></h2>
    <table border="0" class="layout-sp2" role="presentation" aria-label="Identify or GetRecord details">
      <xsl:apply-templates/>
    </table>
  </xsl:template>

  <xsl:template match="oai:ListMetadataFormats">
    <h2><xsl:value-of select="name()"/></h2>
      <xsl:apply-templates/>
  </xsl:template>

  <xsl:template match="oai:ListSets">
    <h2><xsl:value-of select="name()"/></h2>
    <table border="0" class="layout-inner" role="presentation" aria-label="Set list">
      <tr class="valign-top">
        <td class="label-cell"><strong>setSpec</strong></td>
        <td><strong>setName</strong></td>
      </tr>
      <xsl:apply-templates/>
    </table>
  </xsl:template>

  <xsl:template match="oai:ListRecords">
    <h2><xsl:value-of select="name()"/> (<xsl:value-of select="/oai:OAI-PMH/oai:request/@metadataPrefix"/>)</h2>
    <xsl:apply-templates/>
  </xsl:template>

  <xsl:template match="oai:ListIdentifiers">
    <h2><xsl:value-of select="name()"/></h2>
    <table border="0" class="layout-sp2" role="presentation" aria-label="Identifier list">
      <xsl:apply-templates/>
    </table>
  </xsl:template>

  <xsl:template match="oai:error">
    <h2><span style="color: red;"><xsl:value-of select="name()"/></span></h2>
    <table border="0" class="layout-sp2" role="presentation" aria-label="Error details">
      <tr class="valign-top">
        <td class="label-cell-200"><strong><xsl:value-of select="@code"/></strong></td>
        <td><xsl:value-of select="."/></td>
      </tr>
    </table>
  </xsl:template>

  <xsl:template match="oai:record">
    <tr class="valign-top">
      <td>
        <table border="0" class="layout-sp2" role="presentation" aria-label="Record">
          <xsl:apply-templates/>
        </table>
      </td>
    </tr>
  </xsl:template>

  <xsl:template match="oai:header">
    <tr class="valign-top">
      <td class="bg-light">
        <table border="0" class="layout-sp4" role="presentation" aria-label="Record header">
		  <xsl:if test="@status">
			<tr class="valign-top">
			  <td class="label-cell"><strong>status</strong></td>
			  <td><xsl:value-of select="@status"/></td>
			</tr>
		  </xsl:if>
          <xsl:apply-templates/>
        </table>
      </td>
    </tr>
  </xsl:template>

  <xsl:template match="oai:metadata">
    <tr class="valign-top">
      <td>
      <!-- The metadata is written into the textarea as text, never as element nodes. Copied
           elements would be serialized as HTML markup, and a metadata element named "textarea"
           would close this textarea and turn the rest of the record into live HTML. -->
      <textarea class="xml-content-area" style="width:100%; height:200px; font-family:monospace; margin-bottom:10px;"><xsl:apply-templates select="node()" mode="serialize" /></textarea>
      </td>
    </tr>
  </xsl:template>

  <!-- Serialize XML as text. Nothing here may use disable-output-escaping: the output method
       escapes "<" and "&" once more, so the browser shows the markup as text. -->
  <xsl:template match="*" mode="serialize">
    <xsl:text>&lt;</xsl:text>
    <xsl:value-of select="name()"/>
    <xsl:call-template name="serialize-namespaces"/>
    <xsl:apply-templates select="@*" mode="serialize" />
    <xsl:choose>
      <xsl:when test="node()">
        <xsl:text>&gt;</xsl:text>
        <xsl:apply-templates select="node()" mode="serialize" />
        <xsl:text>&lt;/</xsl:text>
        <xsl:value-of select="name()"/>
        <xsl:text>&gt;</xsl:text>
      </xsl:when>
      <xsl:otherwise>
        <xsl:text>/&gt;</xsl:text>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- Declare a namespace where it is new or changed. On the record's root element, also
       declare the namespaces from the OAI-PMH envelope that the record itself uses.
       Browsers without namespace-axis support (Firefox) show no declarations. -->
  <xsl:template name="serialize-namespaces">
    <xsl:variable name="element" select="."/>
    <xsl:variable name="isRoot" select="boolean(parent::oai:metadata)"/>
    <xsl:for-each select="namespace::*[name() != 'xml']">
      <xsl:variable name="prefix" select="name()"/>
      <xsl:variable name="uri" select="string(.)"/>
      <xsl:if test="not($element/../namespace::*[name() = $prefix and string(.) = $uri])
                    or ($isRoot and ($element/descendant-or-self::*[namespace-uri() = $uri]
                                     or $element/descendant-or-self::*/@*[namespace-uri() = $uri]))">
        <xsl:text> xmlns</xsl:text>
        <xsl:if test="$prefix != ''">
          <xsl:text>:</xsl:text>
          <xsl:value-of select="$prefix"/>
        </xsl:if>
        <xsl:text>="</xsl:text>
        <xsl:call-template name="escape-xml">
          <xsl:with-param name="text" select="$uri"/>
        </xsl:call-template>
        <xsl:text>"</xsl:text>
      </xsl:if>
    </xsl:for-each>
  </xsl:template>

  <xsl:template match="@*" mode="serialize">
    <xsl:text> </xsl:text>
    <xsl:value-of select="name()"/>
    <xsl:text>="</xsl:text>
    <xsl:call-template name="escape-xml">
      <xsl:with-param name="text" select="string(.)"/>
    </xsl:call-template>
    <xsl:text>"</xsl:text>
  </xsl:template>

  <xsl:template match="text()" mode="serialize">
    <xsl:call-template name="escape-xml">
      <xsl:with-param name="text" select="string(.)"/>
    </xsl:call-template>
  </xsl:template>

  <xsl:template match="comment()" mode="serialize">
    <xsl:text>&lt;!--</xsl:text>
    <xsl:value-of select="."/>
    <xsl:text>--&gt;</xsl:text>
  </xsl:template>

  <xsl:template match="processing-instruction()" mode="serialize">
    <xsl:text>&lt;?</xsl:text>
    <xsl:value-of select="name()"/>
    <xsl:text> </xsl:text>
    <xsl:value-of select="."/>
    <xsl:text>?&gt;</xsl:text>
  </xsl:template>

  <!-- Percent-encode a value for a URL query string. Every printable ASCII character except the
       unreserved ones (RFC 3986) is encoded, so a value cannot add parameters (&), end the query (#)
       or break out of the link. XSLT 1.0 has no access to code points, so non-ASCII characters are
       left as they are; the browser encodes them as UTF-8. Long values are split in half first, so
       the recursion depth stays small. -->
  <xsl:variable name="url-unreserved" select="'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~'"/>
  <xsl:variable name="url-ascii"><xsl:text> !"#$%&amp;'()*+,-./0123456789:;&lt;=&gt;?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\]^_`abcdefghijklmnopqrstuvwxyz{|}~</xsl:text></xsl:variable>
  <xsl:template name="url-encode">
    <xsl:param name="text"/>
    <xsl:variable name="length" select="string-length($text)"/>
    <xsl:choose>
      <xsl:when test="$length &gt; 1">
        <xsl:variable name="half" select="floor($length div 2)"/>
        <xsl:call-template name="url-encode">
          <xsl:with-param name="text" select="substring($text, 1, $half)"/>
        </xsl:call-template>
        <xsl:call-template name="url-encode">
          <xsl:with-param name="text" select="substring($text, $half + 1)"/>
        </xsl:call-template>
      </xsl:when>
      <xsl:when test="$length = 0"/>
      <xsl:when test="contains($url-unreserved, $text)">
        <xsl:value-of select="$text"/>
      </xsl:when>
      <xsl:when test="contains($url-ascii, $text)">
        <xsl:variable name="code" select="string-length(substring-before($url-ascii, $text)) + 32"/>
        <xsl:value-of select="concat('%', substring('0123456789ABCDEF', floor($code div 16) + 1, 1), substring('0123456789ABCDEF', $code mod 16 + 1, 1))"/>
      </xsl:when>
      <xsl:when test="$text = '&#9;'">%09</xsl:when>
      <xsl:when test="$text = '&#10;'">%0A</xsl:when>
      <xsl:when test="$text = '&#13;'">%0D</xsl:when>
      <xsl:otherwise>
        <xsl:value-of select="$text"/>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <!-- Add a link attribute (href or src) whose URL comes from the data, but only for http(s)
       URLs, and for mailto: in an href. Any other scheme, e.g. javascript: or data:, gets no
       attribute at all, so the value is shown as text only. -->
  <xsl:template name="link-attribute">
    <xsl:param name="name"/>
    <xsl:param name="url"/>
    <xsl:variable name="trimmed" select="normalize-space($url)"/>
    <xsl:variable name="lower" select="translate($trimmed, 'ABCDEFGHIJKLMNOPQRSTUVWXYZ', 'abcdefghijklmnopqrstuvwxyz')"/>
    <xsl:if test="starts-with($lower, 'https://') or starts-with($lower, 'http://')
                  or ($name = 'href' and starts-with($lower, 'mailto:'))">
      <xsl:attribute name="{$name}"><xsl:value-of select="$trimmed"/></xsl:attribute>
    </xsl:if>
  </xsl:template>

  <!-- XML-escape &, <, > and " so the text reads as the XML it came from -->
  <xsl:template name="escape-xml">
    <xsl:param name="text"/>
    <xsl:variable name="amp">
      <xsl:call-template name="replace">
        <xsl:with-param name="text" select="$text"/>
        <xsl:with-param name="from" select="'&amp;'"/>
        <xsl:with-param name="to" select="'&amp;amp;'"/>
      </xsl:call-template>
    </xsl:variable>
    <xsl:variable name="lt">
      <xsl:call-template name="replace">
        <xsl:with-param name="text" select="string($amp)"/>
        <xsl:with-param name="from" select="'&lt;'"/>
        <xsl:with-param name="to" select="'&amp;lt;'"/>
      </xsl:call-template>
    </xsl:variable>
    <xsl:variable name="gt">
      <xsl:call-template name="replace">
        <xsl:with-param name="text" select="string($lt)"/>
        <xsl:with-param name="from" select="'&gt;'"/>
        <xsl:with-param name="to" select="'&amp;gt;'"/>
      </xsl:call-template>
    </xsl:variable>
    <xsl:call-template name="replace">
      <xsl:with-param name="text" select="string($gt)"/>
      <xsl:with-param name="from" select="'&quot;'"/>
      <xsl:with-param name="to" select="'&amp;quot;'"/>
    </xsl:call-template>
  </xsl:template>

  <!-- Replace a single character. Long strings are split in half first, so the recursion depth
       stays small even for text with thousands of occurrences (no StackOverflowError). -->
  <xsl:template name="replace">
    <xsl:param name="text"/>
    <xsl:param name="from"/>
    <xsl:param name="to"/>
    <xsl:variable name="length" select="string-length($text)"/>
    <xsl:choose>
      <xsl:when test="not(contains($text, $from))">
        <xsl:value-of select="$text"/>
      </xsl:when>
      <xsl:when test="$length &gt; 64">
        <xsl:variable name="half" select="floor($length div 2)"/>
        <xsl:call-template name="replace">
          <xsl:with-param name="text" select="substring($text, 1, $half)"/>
          <xsl:with-param name="from" select="$from"/>
          <xsl:with-param name="to" select="$to"/>
        </xsl:call-template>
        <xsl:call-template name="replace">
          <xsl:with-param name="text" select="substring($text, $half + 1)"/>
          <xsl:with-param name="from" select="$from"/>
          <xsl:with-param name="to" select="$to"/>
        </xsl:call-template>
      </xsl:when>
      <xsl:when test="contains($text, $from)">
        <xsl:value-of select="substring-before($text, $from)"/>
        <xsl:value-of select="$to"/>
        <xsl:call-template name="replace">
          <xsl:with-param name="text" select="substring-after($text, $from)"/>
          <xsl:with-param name="from" select="$from"/>
          <xsl:with-param name="to" select="$to"/>
        </xsl:call-template>
      </xsl:when>
      <xsl:otherwise>
        <xsl:value-of select="$text"/>
      </xsl:otherwise>
    </xsl:choose>
  </xsl:template>

  <xsl:template match="oai:set" >
    <tr class="valign-top">
      <xsl:apply-templates/>
    </tr>
  </xsl:template>

  <xsl:template match="oai:setSpec">
    <td class="label-cell"><a><xsl:attribute name="href"><%=request.getContextPath()%>/OAIHandler?verb=ListRecords&amp;renderHtml=true&amp;metadataPrefix=oai_dc&amp;set=<xsl:call-template name="url-encode"><xsl:with-param name="text" select="string(.)"/></xsl:call-template></xsl:attribute><xsl:value-of select="."/></a></td>
  </xsl:template>

  <xsl:template match="oai:setName">
    <td><xsl:value-of select="."/></td>
  </xsl:template>

  <xsl:template match="oai:responseDate">
    <tr class="valign-top">
      <td class="label-cell"><strong><xsl:value-of select="name()"/></strong></td>
      <td><xsl:value-of select="."/></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai:request">
    <tr class="valign-top">
      <td class="label-cell"><strong><xsl:value-of select="name()"/></strong></td>
      <td><xsl:value-of select="."/>?verb=<xsl:value-of select="@verb"/></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai:*">
    <tr class="valign-top">
      <td class="label-cell"><strong><xsl:value-of select="name()"/></strong></td>
      <td><xsl:value-of select="."/></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai:adminEmail">
    <tr class="valign-top">
      <td class="label-cell"><strong><xsl:value-of select="name()"/></strong></td>
      <td><cite><a><xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'href'"/><xsl:with-param name="url" select="string(.)"/></xsl:call-template><xsl:value-of select="."/></a></cite></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai:resumptionToken">
    <tr class="valign-top">
      <td>ResumptionToken: <a><xsl:attribute name="href"><%=request.getContextPath()%>/OAIHandler?verb=<xsl:call-template name="url-encode"><xsl:with-param name="text" select="string(//oai:OAI-PMH/oai:request/@verb)"/></xsl:call-template>&amp;renderHtml=true&amp;resumptionToken=<xsl:call-template name="url-encode"><xsl:with-param name="text" select="string(.)"/></xsl:call-template></xsl:attribute><xsl:value-of select="."/></a></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai:identifier">
    <tr class="valign-top">
      <td><strong><xsl:value-of select="name()"/></strong></td>
      <td><a><xsl:attribute name="href"><%=request.getContextPath()%>/OAIHandler?verb=GetRecord&amp;renderHtml=true&amp;metadataPrefix=<xsl:choose><xsl:when test="/oai:OAI-PMH/oai:request/@metadataPrefix"><xsl:call-template name="url-encode"><xsl:with-param name="text" select="string(/oai:OAI-PMH/oai:request/@metadataPrefix)"/></xsl:call-template></xsl:when><xsl:otherwise>oai_dc</xsl:otherwise></xsl:choose>&amp;identifier=<xsl:call-template name="url-encode"><xsl:with-param name="text" select="string(.)"/></xsl:call-template></xsl:attribute><xsl:value-of select="."/></a></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai:description">
    <tr class="valign-top">
      <td><strong><xsl:value-of select="name()"/></strong></td>
      <td><xsl:apply-templates/></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai_id:oai-identifier">
    <table border="0" class="layout-plain" role="presentation" aria-label="OAI identifier">
    <tr class="valign-top">
      <td><strong><xsl:value-of select="name()"/>:</strong></td>
    </tr>
    <xsl:apply-templates/>
    </table>
  </xsl:template>

  <xsl:template match="oai_id:*">
    <tr class="valign-top">
      <td><strong><xsl:value-of select="name()"/></strong></td>
      <td><xsl:apply-templates/></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai_branding:branding">
    <table border="0" class="layout-plain" role="presentation" aria-label="Branding information">
    <xsl:apply-templates/>
    </table>
  </xsl:template>

  <xsl:template match="oai_branding:metadataRendering">
    <tr class="valign-top">
      <td><strong><xsl:value-of select="name()"/></strong></td>
      <td>
        <a>
          <xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'href'"/><xsl:with-param name="url" select="string(.)"/></xsl:call-template>
          <xsl:attribute name="type">
            <xsl:value-of select="@mimeType"/>
          </xsl:attribute>
          <xsl:value-of select="@metadataNamespace"/>
        </a>
      </td>
    </tr>
  </xsl:template>

  <xsl:template match="oai_branding:collectionIcon">
    <tr class="valign-top">
      <td><strong><xsl:value-of select="name()"/></strong></td>
      <td>
        <a>
          <xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'href'"/><xsl:with-param name="url" select="string(oai_branding:link)"/></xsl:call-template>
          <img>
            <xsl:attribute name="width">
              <xsl:value-of select="oai_branding:width"/>
            </xsl:attribute>
            <xsl:attribute name="height">
              <xsl:value-of select="oai_branding:height"/>
            </xsl:attribute>
            <xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'src'"/><xsl:with-param name="url" select="string(oai_branding:url)"/></xsl:call-template>
            <xsl:attribute name="alt">
              <xsl:value-of select="oai_branding:title"/>
            </xsl:attribute>
          </img>
        </a>
      </td>
    </tr>
  </xsl:template>

  <xsl:template match="oai_branding:*">
    <tr class="valign-top">
      <td><strong><xsl:value-of select="name()"/></strong></td>
      <td><xsl:apply-templates/></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai:metadataFormat">
    <table border="0" class="layout-inner" role="presentation" aria-label="Metadata format">
      <tr class="valign-top"><td class="label-cell"><strong>metadataPrefix</strong></td><td><a><xsl:attribute name="href"><%=request.getContextPath()%>/OAIHandler?verb=ListRecords&amp;renderHtml=true&amp;metadataPrefix=<xsl:call-template name="url-encode"><xsl:with-param name="text" select="string(oai:metadataPrefix)"/></xsl:call-template></xsl:attribute><xsl:value-of select="oai:metadataPrefix"/></a></td></tr>
        <tr class="valign-top"><td class="label-cell"><strong>schema</strong></td><td><a><xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'href'"/><xsl:with-param name="url" select="string(oai:schema)"/></xsl:call-template><xsl:value-of select="oai:schema"/></a></td></tr>
        <tr class="valign-top"><td class="label-cell"><strong>metadataNamespace</strong></td><td><a><xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'href'"/><xsl:with-param name="url" select="string(oai:metadataNamespace)"/></xsl:call-template><xsl:value-of select="oai:metadataNamespace"/></a></td></tr>
    </table>
    <hr/>
  </xsl:template>

  <xsl:template match="oai_dc:dc">
        <table border="0" class="layout-sp4" role="presentation" aria-label="Dublin Core metadata">
          <xsl:apply-templates/>
        </table>
  </xsl:template>

  <xsl:template match="oai_etdms:thesis">
        <table border="0" class="layout-sp4" role="presentation" aria-label="ETD-MS thesis metadata">
          <xsl:apply-templates/>
        </table>
  </xsl:template>

  <xsl:template match="dc:identifier">
    <tr class="valign-top">
      <td><strong><xsl:value-of select="name()"/></strong></td>
      <td><a><xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'href'"/><xsl:with-param name="url" select="string(.)"/></xsl:call-template><xsl:value-of select="."/></a></td>
    </tr>
  </xsl:template>

  <xsl:template match="dc:*">
    <tr class="valign-top">
      <td class="label-cell"><strong><xsl:value-of select="name()"/></strong></td>
      <td><xsl:value-of select="."/></td>
    </tr>
  </xsl:template>

  <xsl:template match="oai_etdms:*">
    <tr class="valign-top">
      <td class="label-cell"><strong><xsl:value-of select="name()"/></strong></td>
      <xsl:if test="@resource">
        <td><a><xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'href'"/><xsl:with-param name="url" select="string(@resource)"/></xsl:call-template><xsl:value-of select="."/></a></td>
      </xsl:if>
      <xsl:if test="not(@resource)">
        <td><xsl:value-of select="."/></td>
      </xsl:if>
    </tr>
  </xsl:template>

  <xsl:template match="toolkit:toolkit">
    <table border="0" class="layout-plain" role="presentation" aria-label="Toolkit information">
      <tr class="valign-top"><td class="label-cell"><strong><xsl:value-of select="name()"/></strong></td>
        <td>
    <a>
      <xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'href'"/><xsl:with-param name="url" select="string(toolkit:URL)"/></xsl:call-template>
      <img border="0">
        <xsl:attribute name="alt">
          <xsl:value-of select="toolkit:title"/>
        </xsl:attribute>
        <xsl:call-template name="link-attribute"><xsl:with-param name="name" select="'src'"/><xsl:with-param name="url" select="string(toolkit:toolkitIcon)"/></xsl:call-template>
      </img>
    </a>
    (version <xsl:value-of select="toolkit:version"/>)
        </td>
      </tr>
    </table>
  </xsl:template>

</xsl:stylesheet>