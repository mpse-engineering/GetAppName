package com.github.mpseengineering.getappnameservice;

public class TextUtility
{
	public static final char QUOTATION = '"';
	public static final char Q = QUOTATION;
	public static final char COLON = ':';
	public static final char C = COLON;

	public static final char TAB = '\t';
	public static final char NL = '\n';
	public static final String EMPTY_STRING = "";
	public static final char COMMA = ',';
	public static final String COMMA_NL = ",\n";
	public static final String COMMA_SPACE = ", ";

	/**
	 * RFC 8259 Compliant
	 *
	 * @param varString
	 * @return
	 */
	public static String escapeJSONString(String varString)
	{
		if (varString == null || varString.isEmpty())
			return TextUtility.EMPTY_STRING;

		StringBuilder aBuffer = new StringBuilder(varString.length() + 16);
		for (int aCharIndex = 0; aCharIndex < varString.length(); aCharIndex++)
		{
			char aChar = varString.charAt(aCharIndex);
			switch (aChar)
			{
				case '"':
					aBuffer.append("\\\"");
					break;
				case '\\':
					aBuffer.append("\\\\");
					break;
				case '\b':
					aBuffer.append("\\b");
					break;
				case '\f':
					aBuffer.append("\\f");
					break;
				case '\n':
					aBuffer.append("\\n");
					break;
				case '\r':
					aBuffer.append("\\r");
					break;
				case '\t':
					aBuffer.append("\\t");
					break;
				default:
					if (aChar < 0x20)
						aBuffer.append(String.format("\\u%04x", (int) aChar));
					else
						aBuffer.append(aChar);
					break;
			}
		}
		return aBuffer.toString();
	}

	public static String getJSONAttribute(String varAttribute, String varAttributeValue)
	{
		StringBuilder aBuffer = new StringBuilder(128);
		aBuffer.append(TextUtility.QUOTATION).append(varAttribute).append(TextUtility.QUOTATION)//
				.append(TextUtility.COLON)//
				.append(TextUtility.QUOTATION).append(escapeJSONString(varAttributeValue)).append(TextUtility.QUOTATION);
		return (aBuffer.toString());
	}

	public static String getJSONAttribute(String varAttribute, int varAttributeValue)
	{
		StringBuilder aBuffer = new StringBuilder(128);
		aBuffer.append(TextUtility.QUOTATION).append(varAttribute).append(TextUtility.QUOTATION)//
				.append(TextUtility.COLON)//
				.append(varAttributeValue);
		return (aBuffer.toString());
	}

	public static String stripNumericSuffix(String varName)
	{
		int aLastUnderscore = varName.lastIndexOf('_');
		if (aLastUnderscore <= 0 || aLastUnderscore >= varName.length() - 1)
			return null;

		String aSuffix = varName.substring(aLastUnderscore + 1);
		for (int i = 0; i < aSuffix.length(); i++)
		{
			if (!Character.isDigit(aSuffix.charAt(i)))
				return null;
		}
		return varName.substring(0, aLastUnderscore);
	}
}
