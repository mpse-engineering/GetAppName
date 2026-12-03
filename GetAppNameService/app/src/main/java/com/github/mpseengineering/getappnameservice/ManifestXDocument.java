package com.github.mpseengineering.getappnameservice;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.xpath.XPath;
import javax.xml.xpath.XPathConstants;
import javax.xml.xpath.XPathExpressionException;
import javax.xml.xpath.XPathFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 *
 * 
 * <pre>
 <code>
 ### Usage Example (Zero `Context`, Works on Installed `ApplicationInfo.sourceDir` or Any `.apk` File)
	// Works with ApplicationInfo.sourceDir or any raw APK path on disk:
	ManifestXDocument  manifest = ManifestXDocument .manifestFromAPK(appInfo.sourceDir);
	
	// 1. Query <overlay> tags directly:
	List<Element> overlays = manifest.getElementsByTag("overlay");
	if (!overlays.isEmpty()) {
	    String targetPkg = ManifestXDocument .getAndroidAttribute(overlays.get(0), "targetPackage");
	    String targetName = ManifestXDocument .getAndroidAttribute(overlays.get(0), "targetName");
	}
	boolean isOverlay      = manifest.queryBoolean("boolean(/manifest/overlay)");
	String targetPkg       = manifest.queryString("string(/manifest/overlay/@android:targetPackage)");
	boolean isStaticLib    = manifest.queryBoolean("boolean(/manifest/application/static-library)");
	boolean isSdkLib       = manifest.queryBoolean("boolean(/manifest/application/sdk-library)");
	boolean isDynamicLib   = manifest.queryBoolean("boolean(/manifest/application/library)");
	List<Element> perms    = manifest.queryElements("/manifest/uses-permission");

	// 2. Or dump the entire decoded AndroidManifest.xml as readable text:
	String xmlText = manifest.toXmlString();
 </code>
 * </pre>
 * 
 */
public class ManifestXDocument
{

	private static final String ANDROID_NS = "http://schemas.android.com/apk/res/android";
	private static final String MANIFEST = "AndroidManifest.xml";

	// ResChunk_header types
	private static final int RES_STRING_POOL_TYPE = 0x0001;
	private static final int RES_XML_TYPE = 0x0003;
	private static final int RES_XML_START_NAMESPACE_TYPE = 0x0100;
	private static final int RES_XML_END_NAMESPACE_TYPE = 0x0101;
	private static final int RES_XML_START_ELEMENT_TYPE = 0x0102;
	private static final int RES_XML_END_ELEMENT_TYPE = 0x0103;
	private static final int RES_XML_CDATA_TYPE = 0x0104;
	private static final int RES_XML_RESOURCE_MAP_TYPE = 0x0180;

	// ResStringPool_header flags
	private static final int UTF8_FLAG = 1 << 8;

	// Res_value data types (android.util.TypedValue)
	private static final int TYPE_NULL = 0x00;
	private static final int TYPE_REFERENCE = 0x01;
	private static final int TYPE_ATTRIBUTE = 0x02;
	private static final int TYPE_STRING = 0x03;
	private static final int TYPE_FLOAT = 0x04;
	private static final int TYPE_DIMENSION = 0x05;
	private static final int TYPE_FRACTION = 0x06;
	private static final int TYPE_DYNAMIC_REFERENCE = 0x07;
	private static final int TYPE_INT_DEC = 0x10;
	private static final int TYPE_INT_HEX = 0x11;
	private static final int TYPE_INT_BOOLEAN = 0x12;
	private static final int TYPE_FIRST_COLOR_INT = 0x1c;
	private static final int TYPE_LAST_COLOR_INT = 0x1f;

	private static final String[] DIMENSION_UNITS = { "px", "dp", "sp", "pt", "in", "mm", "", "" };
	private static final String[] FRACTION_UNITS = { "%", "%p", "", "", "", "", "", "" };

	private final Document oDocument;
	private final XPath oXPath;

	private final String[] oStringPool;
	private final int[] oResourceMap;

	private ManifestXDocument(Document varDocument, String[] varStringPool, int[] varResourceMap)
	{
		oDocument = varDocument;
		oXPath = createAndroidXPath();

		oStringPool = varStringPool;
		oResourceMap = varResourceMap;
	}

	/**
	 * Parses AndroidManifest.xml directly from an APK file path (no Context needed).
	 */
	public static ManifestXDocument manifestFromAPK(String varAPKPath) throws Exception
	{
		return (manifestFromAPK(new File(varAPKPath)));
	}

	/**
	 * Parses AndroidManifest.xml directly from an APK File (no Context needed).
	 */
	public static ManifestXDocument manifestFromAPK(File varAPKFile) throws Exception
	{
		try (ZipFile tmpZipFile = new ZipFile(varAPKFile))
		{
			ZipEntry aZipEntry = tmpZipFile.getEntry(MANIFEST);
			if (aZipEntry == null)
				throw new IllegalArgumentException("AndroidManifest.xml not found in APK: " + varAPKFile);

			try (InputStream is = tmpZipFile.getInputStream(aZipEntry))
			{
				return (manifestFromStream(is));
			}
		}
	}

	/**
	 * Parses a standalone binary AndroidManifest.xml file.
	 */
	public static ManifestXDocument manifestFromBinaryXmlFile(File varXMLFile) throws Exception
	{
		try (InputStream is = new FileInputStream(varXMLFile))
		{
			return (manifestFromStream(is));
		}
	}

	/**
	 * Parses binary AXML from an InputStream.
	 */
	public static ManifestXDocument manifestFromStream(InputStream varInputStream) throws Exception
	{
		ByteArrayOutputStream aBuffer = new ByteArrayOutputStream();
		byte[] tmpBytes = new byte[8192];
		int aBytesCount;
		while ((aBytesCount = varInputStream.read(tmpBytes)) != -1)
			aBuffer.write(tmpBytes, 0, aBytesCount);

		return (manifestFromBytes(aBuffer.toByteArray()));
	}

	private static XPath createAndroidXPath()
	{
		XPath theXPath = XPathFactory.newInstance().newXPath();
		// Registers the "android:" prefix so XPath expressions like "@android:name" work out of the box
		theXPath.setNamespaceContext(new NamespaceContext()
			{
				@Override
				public String getNamespaceURI(String prefix)
				{
					if ("android".equals(prefix))
						return ANDROID_NS;
					if ("xml".equals(prefix))
						return XMLConstants.XML_NS_URI;
					return XMLConstants.NULL_NS_URI;
				}

				@Override
				public String getPrefix(String namespaceURI)
				{
					return ANDROID_NS.equals(namespaceURI) ? "android" : null;
				}

				@Override
				public Iterator<String> getPrefixes(String namespaceURI)
				{
					List<String> list = new ArrayList<>();
					if (ANDROID_NS.equals(namespaceURI))
						list.add("android");
					return list.iterator();
				}
			});
		return theXPath;
	}

	/**
	 * Parses binary AXML from a raw byte array.
	 */
	public static ManifestXDocument manifestFromBytes(byte[] varData) throws Exception
	{
		ByteBuffer aBuffer = ByteBuffer.wrap(varData).order(ByteOrder.LITTLE_ENDIAN);

		int aFileType = aBuffer.getShort() & 0xFFFF;
		int aFileHeaderSize = aBuffer.getShort() & 0xFFFF;
		int aFileSize = aBuffer.getInt();

		if (aFileType != RES_XML_TYPE)
			throw new IllegalArgumentException("Invalid AXML header type: 0x" + Integer.toHexString(aFileType));

		aBuffer.position(aFileHeaderSize);

		DocumentBuilderFactory aFactory = DocumentBuilderFactory.newInstance();
		aFactory.setNamespaceAware(true);
		DocumentBuilder aBuilder = aFactory.newDocumentBuilder();
		Document theDocument = aBuilder.newDocument();

		String[] tmpStrings = new String[0];
		int[] tmpResMap = new int[0];
		Map<String, String> aNSUriToPrefix = new HashMap<>();
		Element tmpCurrentElement = null;

		int aChuckLimit = Math.min(aFileSize, varData.length);
		while (aBuffer.position() + 8 <= aChuckLimit)
		{
			int tmpChunkStart = aBuffer.position();
			int tmpChunkType = aBuffer.getShort() & 0xFFFF;
			int tmpHeaderSize = aBuffer.getShort() & 0xFFFF;
			int tmpChunkSize = aBuffer.getInt();

			if (tmpChunkSize < 8 || tmpChunkStart + tmpChunkSize > aChuckLimit)
				break;

			switch (tmpChunkType)
			{
				case RES_STRING_POOL_TYPE:
					tmpStrings = parseStringPool(aBuffer, tmpChunkStart, tmpHeaderSize);
					break;

				case RES_XML_RESOURCE_MAP_TYPE:
					tmpResMap = parseResourceMap(aBuffer, tmpChunkStart, tmpHeaderSize, tmpChunkSize);
					break;

				case RES_XML_START_NAMESPACE_TYPE:
				{
					aBuffer.position(tmpChunkStart + tmpHeaderSize);
					int tmpPrefixIdx = aBuffer.getInt();
					int tmpURIIndex = aBuffer.getInt();
					String tmpPrefix = getString(tmpStrings, tmpPrefixIdx);
					String tmpURI = getString(tmpStrings, tmpURIIndex);
					if (tmpURI != null && tmpPrefix != null)
						aNSUriToPrefix.put(tmpURI, tmpPrefix);
					break;
				}

				case RES_XML_END_NAMESPACE_TYPE:
					// Namespace scope closed
					break;

				case RES_XML_START_ELEMENT_TYPE:
				{
					aBuffer.position(tmpChunkStart + tmpHeaderSize);
					int tmpNSIndex = aBuffer.getInt();
					int tmpNameIndex = aBuffer.getInt();
					int tmpAttribueStart = aBuffer.getShort() & 0xFFFF;
					int tmpAtrributeSize = aBuffer.getShort() & 0xFFFF;
					int tmpAttribueCount = aBuffer.getShort() & 0xFFFF;
					// Skip idIndex, classIndex, styleIndex (3 * uint16 = 6 bytes)

					String tmpTagName = getString(tmpStrings, tmpNameIndex);
					String tmpTagNS = getString(tmpStrings, tmpNSIndex);
					Element anElement = (tmpTagNS != null && !tmpTagNS.isEmpty()) ? theDocument.createElementNS(tmpTagNS, tmpTagName) : theDocument.createElement(tmpTagName);

					int attrBase = tmpChunkStart + tmpHeaderSize + tmpAttribueStart;
					for (int anIndex = 0; anIndex < tmpAttribueCount; anIndex++)
					{
						int tmpOffset = attrBase + (anIndex * tmpAtrributeSize);
						aBuffer.position(tmpOffset);

						int tmptmpAttribueIndex = aBuffer.getInt();
						int tmpAttribueNmeIndex = aBuffer.getInt();
						int tmpAttribueRawValueIndex = aBuffer.getInt();
						// Res_value (8 bytes): uint16 size, uint8 res0, uint8 dataType, uint32 data
						// int valSize = aBuffer.getShort() & 0xFFFF;
						// int res0 = aBuffer.get() & 0xFF;
						int tmpDataType = aBuffer.get() & 0xFF;
						int tmpAttribueData = aBuffer.getInt();

						String tmpAttribueName = resolveAttributeName(tmpStrings, tmpResMap, tmpAttribueNmeIndex);
						String tmpAttribueNS = getString(tmpStrings, tmptmpAttribueIndex);
						String tmpAttribueValue = decodeTypedValue(tmpStrings, tmpAttribueRawValueIndex, tmpDataType, tmpAttribueData);

						if (tmpAttribueNS != null && !tmpAttribueNS.isEmpty())
						{
							String tmpPrefix = aNSUriToPrefix.get(tmpAttribueNS);
							if (tmpPrefix == null && ANDROID_NS.equals(tmpAttribueNS))
								tmpPrefix = "android";

							String tmpQName = (tmpPrefix != null && !tmpPrefix.isEmpty()) ? (tmpPrefix + ":" + tmpAttribueName) : tmpAttribueName;
							anElement.setAttributeNS(tmpAttribueNS, tmpQName, tmpAttribueValue);
						}
						else
							anElement.setAttribute(tmpAttribueName, tmpAttribueValue);
					}

					if (tmpCurrentElement == null)
						theDocument.appendChild(anElement);
					else
						tmpCurrentElement.appendChild(anElement);
					tmpCurrentElement = anElement;
					break;
				}

				case RES_XML_END_ELEMENT_TYPE:
				{
					if (tmpCurrentElement != null && tmpCurrentElement.getParentNode() instanceof Element)
						tmpCurrentElement = (Element) tmpCurrentElement.getParentNode();
					else
						tmpCurrentElement = null;
					break;
				}
				case RES_XML_CDATA_TYPE:
				{
					aBuffer.position(tmpChunkStart + tmpHeaderSize);
					int tmpRawDataIndex = aBuffer.getInt();
					String tmpCData = getString(tmpStrings, tmpRawDataIndex);
					if (tmpCurrentElement != null && tmpCData != null)
						tmpCurrentElement.appendChild(theDocument.createTextNode(tmpCData));
					break;
				}
			}
			aBuffer.position(tmpChunkStart + tmpChunkSize);
		}
		return (new ManifestXDocument(theDocument, tmpStrings, tmpResMap));
	}

	private static String[] parseStringPool(ByteBuffer varByteBuffer, int varChunkStart, int varHeaderSize)
	{
		varByteBuffer.position(varChunkStart + 8);
		int aStringCount = varByteBuffer.getInt();
		// advance buffer, read StyleCount
		varByteBuffer.getInt();
		int tmpFlags = varByteBuffer.getInt();
		int aStringsStart = varByteBuffer.getInt();
		// advance buffer, read StylesStart
		varByteBuffer.getInt();
		boolean isUTF8 = (tmpFlags & UTF8_FLAG) != 0;
		varByteBuffer.position(varChunkStart + varHeaderSize);
		int[] theOffsets = new int[aStringCount];

		for (int anIndex = 0; anIndex < aStringCount; anIndex++)
			theOffsets[anIndex] = varByteBuffer.getInt();
		int aDataBase = varChunkStart + aStringsStart;
		String[] theResult = new String[aStringCount];
		for (int anIndex = 0; anIndex < aStringCount; anIndex++)
		{
			int tmpStringPos = aDataBase + theOffsets[anIndex];
			varByteBuffer.position(tmpStringPos);
			if (isUTF8)
			{
				// UTF-8 strings have two length prefixes: charLen (u8/u16) and byteLen (u8/u16)
				readUtf8Length(varByteBuffer);
				int tmpByteLen = readUtf8Length(varByteBuffer);
				byte[] tmpBytes = new byte[tmpByteLen];
				varByteBuffer.get(tmpBytes);
				theResult[anIndex] = new String(tmpBytes, StandardCharsets.UTF_8);
			}
			else
			{
				// UTF-16LE strings have a u16 (or two u16) char count followed by UTF-16LE code units
				int tmpCharLen = readUtf16Length(varByteBuffer);
				byte[] tmpBytes = new byte[tmpCharLen * 2];
				varByteBuffer.get(tmpBytes);
				theResult[anIndex] = new String(tmpBytes, StandardCharsets.UTF_16LE);
			}
		}
		return (theResult);
	}

	private static int readUtf8Length(ByteBuffer varByteBuffer)
	{
		int theFirst = varByteBuffer.get() & 0xFF;
		if ((theFirst & 0x80) != 0)
		{
			int theSecond = varByteBuffer.get() & 0xFF;
			return (((theFirst & 0x7F) << 8) | theSecond);
		}
		return (theFirst);
	}

	private static int readUtf16Length(ByteBuffer varByteBuffer)
	{
		int theFirst = varByteBuffer.getShort() & 0xFFFF;
		if ((theFirst & 0x8000) != 0)
		{
			int second = varByteBuffer.getShort() & 0xFFFF;
			return (((theFirst & 0x7FFF) << 16) | second);
		}
		return (theFirst);
	}

	private static int[] parseResourceMap(ByteBuffer varByteBuffer, int varChunkStart, int varHeaderSize, int varChunkSize)
	{
		int aCount = (varChunkSize - varHeaderSize) / 4;
		int[] theMap = new int[aCount];
		varByteBuffer.position(varChunkStart + varHeaderSize);

		for (int anIndexi = 0; anIndexi < aCount; anIndexi++)
			theMap[anIndexi] = varByteBuffer.getInt();

		return (theMap);
	}

	private static String resolveAttributeName(String[] varStrings, int[] varResMap, int varNameIndex)
	{
		String theName = getString(varStrings, varNameIndex);
		if (theName != null && !theName.isEmpty())
			return (theName);
		// Fallback if string pool stripped attribute name but kept Android resource ID
		if (varNameIndex >= 0 && varNameIndex < varResMap.length)
			return ("attr_0x" + Integer.toHexString(varResMap[varNameIndex]));
		return ("unknown");
	}

	private static String decodeTypedValue(String[] varStrings, int varRawValueIndex, int varDataType, int varData)
	{
		if (varDataType == TYPE_STRING)
		{
			String theValue = getString(varStrings, varData);
			return theValue != null ? theValue : "";
		}
		if (varRawValueIndex >= 0)
		{
			String aRawValue = getString(varStrings, varRawValueIndex);
			if (aRawValue != null)
				return (aRawValue);
		}
		switch (varDataType)
		{
			case TYPE_NULL:
				return ("");
			case TYPE_REFERENCE:
			case TYPE_DYNAMIC_REFERENCE:
				return (String.format("@0x%08x", varData));
			case TYPE_ATTRIBUTE:
				return (String.format("?0x%08x", varData));
			case TYPE_FLOAT:
				return (Float.toString(Float.intBitsToFloat(varData)));
			case TYPE_DIMENSION:
				return (complexToFloat(varData) + DIMENSION_UNITS[varData & 0x0F]);
			case TYPE_FRACTION:
				return ((complexToFloat(varData) * 100f) + FRACTION_UNITS[varData & 0x0F]);
			case TYPE_INT_DEC:
				return (Integer.toString(varData));
			case TYPE_INT_HEX:
				return ("0x" + Integer.toHexString(varData));
			case TYPE_INT_BOOLEAN:
				return (varData != 0 ? "true" : "false");
			default:
				if (varDataType >= TYPE_FIRST_COLOR_INT && varDataType <= TYPE_LAST_COLOR_INT)
					return (String.format("#%08x", varData));
				return ("0x" + Integer.toHexString(varData));
		}
	}

	private static float complexToFloat(int varComplex)
	{
		final float[] aRADIX_MULTS = { 1.0f / (1 << 23), 1.0f / (1 << 15), 1.0f / (1 << 8), 1.0f };
		int aMantissa = (varComplex & 0xFFFFFF00);
		int aRadix = (varComplex >> 4) & 0x03;
		return (aMantissa * aRADIX_MULTS[aRadix]);
	}

	private static String getString(String[] varPool, int varIndex)
	{
		if (varIndex < 0 || varIndex >= varPool.length)
			return (null);
		return (varPool[varIndex]);
	}

	// --- Query Helpers ---
	public Document getDocument()
	{
		return (oDocument);
	}

	public String[] getStringPool()
	{
		return (oStringPool);
	}

	public int[] getResourceMap()
	{
		return (oResourceMap);
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	public List getElementsByTag(String varTagName)
	{
		List theResults = new ArrayList<>();
		NodeList nodes = oDocument.getElementsByTagName(varTagName);
		for (int i = 0; i < nodes.getLength(); i++)
		{
			if (nodes.item(i) instanceof Element)
				theResults.add(nodes.item(i));
		}
		return (theResults);
	}

	public static String getAndroidAttribute(Element varElement, String varAttrName)
	{
		if (varElement == null)
			return null;
		if (varElement.hasAttributeNS(ANDROID_NS, varAttrName))
			return (varElement.getAttributeNS(ANDROID_NS, varAttrName));
		if (varElement.hasAttribute("android:" + varAttrName))
			return (varElement.getAttribute("android:" + varAttrName));
		return (null);
	}

	/**
	 * Evaluates an XPath expression returning matching Elements (e.g., "/manifest/overlay", "//uses-permission[@android:name]",
	 * "//application/static-library").
	 */
	public List<Element> queryElements(String varXPathExpression) throws XPathExpressionException
	{
		List<Element> theResults = new ArrayList<>();
		NodeList aNodeList = (NodeList) oXPath.evaluate(varXPathExpression, oDocument, XPathConstants.NODESET);
		if (aNodeList != null)
		{
			for (int anIndex = 0; anIndex < aNodeList.getLength(); anIndex++)
			{
				Node anItem = aNodeList.item(anIndex);
				if (anItem instanceof Element)
					theResults.add((Element) anItem);
			}
		}
		return (theResults);
	}

	/**
	 * Evaluates an XPath expression returning a single string value (e.g., "string(/manifest/overlay/@android:targetPackage)").
	 */
	public String queryString(String varXPathExpression) throws XPathExpressionException
	{
		return ((String) oXPath.evaluate(varXPathExpression, oDocument, XPathConstants.STRING));
	}

	/**
	 * Evaluates a boolean XPath check (e.g., "boolean(/manifest/overlay)").
	 */
	public boolean queryBoolean(String varXPathExpression) throws XPathExpressionException
	{
		Boolean theResult = (Boolean) oXPath.evaluate(varXPathExpression, oDocument, XPathConstants.BOOLEAN);
		return (theResult != null && theResult);
	}

	public String toXmlString() throws Exception
	{
		Transformer aTransformer = TransformerFactory.newInstance().newTransformer();
		aTransformer.setOutputProperty(OutputKeys.INDENT, "yes");
		aTransformer.setOutputProperty("{apache.org}indent-amount", "2");
		StringWriter aWriter = new StringWriter();
		aTransformer.transform(new DOMSource(oDocument), new StreamResult(aWriter));
		return (aWriter.toString());
	}

	@SuppressWarnings("unchecked")
	public static void main(String[] args) throws Exception
	{
		// ManifestXDocument manifest = ManifestXDocument.fromAPK("PATH/Workspace/Chrome.apk");
		ManifestXDocument manifest = ManifestXDocument.manifestFromAPK("PATH/Workspace/WebViewGoogle.apk");

		boolean isOverlay = manifest.queryBoolean("boolean(/manifest/overlay)");
		System.out.println("isOverlay : " + isOverlay);
		String targetPkg = manifest.queryString("string(/manifest/overlay/@android:targetPackage)");
		System.out.println("targetPkg : " + targetPkg);
		boolean isStaticLib = manifest.queryBoolean("boolean(/manifest/application/static-library)");
		System.out.println("isStaticLib : " + isStaticLib);
		boolean isSdkLib = manifest.queryBoolean("boolean(/manifest/application/sdk-library)");
		System.out.println("isSdkLib : " + isSdkLib);
		boolean isDynamicLib = manifest.queryBoolean("boolean(/manifest/application/library)");
		System.out.println("isDynamicLib : " + isDynamicLib);
		// List<Element> perms = manifest.queryElements("/manifest/*[starts-with(name(), 'uses-permission')]");
		// System.out.println("perms : " + perms);
		// for (Element anElement : perms)
		// System.out.println(anElement.getNodeName() + " : " + ManifestXDocument.getAndroidAttribute(anElement, "name"));

		List<Element> usesStaticLibrary = manifest.queryElements("/manifest/application/uses-static-library");
		for (Element anElement : usesStaticLibrary)
		{
			for (int anIndex = 0; anIndex < anElement.getAttributes().getLength(); anIndex++)
				System.out.println("uses-static-library : " + anElement.getAttributes().item(anIndex));
			System.out.println("uses-static-library : " + anElement.getAttribute("android:version") + " : " + Integer.parseInt(anElement.getAttribute("android:version").replace("0x", ""), 16));
		}

		List<Element> overlays = manifest.getElementsByTag("overlay");

		for (Element anElement : overlays)
		{
			System.out.print(ManifestXDocument.getAndroidAttribute(anElement, "priority"));
			System.out.print(" " + ManifestXDocument.getAndroidAttribute(anElement, "category"));
			System.out.println(" " + ManifestXDocument.getAndroidAttribute(anElement, "targetPackage"));
		}

		System.out.println(manifest.toXmlString());

	}
}