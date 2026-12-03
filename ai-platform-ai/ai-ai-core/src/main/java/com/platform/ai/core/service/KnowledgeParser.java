package com.platform.ai.core.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 知识文档解析与切段。
 *
 * <p>支持 txt / md / pdf。相比原平台少了 DOCX、异步任务、版本和租约；
 * 但保留了“类型校验 → 正文上限 → 标题识别 → 800 字切段”的核心步骤。</p>
 */
@Component
public class KnowledgeParser {

    public static final int MAX_BYTES = 10 * 1024 * 1024;
    public static final int MAX_CHARS = 500_000;
    public static final int MAX_CHUNKS = 2_000;

    private static final Pattern MARKDOWN_HEADING = Pattern.compile("^(#{1,6})\\s+(.+)$");
    private static final Pattern CHINESE_HEADING = Pattern.compile("^第[一二三四五六七八九十百零〇0-9]+[章节篇].{0,120}$");

    /**
     * 解析文件并切段。
     *
     * <p>先校验扩展名和大小，再提取正文；正文为空通常意味着扫描版 PDF，
     * 当前不做 OCR，直接报错而不是写入空片段。</p>
     */
    public List<ParsedChunk> parse(byte[] bytes, String fileName) {
        assertSupported(fileName);
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw new IllegalArgumentException("文件为空或超过 10MB");
        }
        String text = switch (extension(fileName)) {
            case "pdf" -> readPdf(bytes);
            default -> decodeUtf8(bytes);
        };
        if (text.length() > MAX_CHARS) {
            throw new IllegalArgumentException("正文超过 50 万字符");
        }
        if (text.isBlank()) {
            throw new IllegalArgumentException("未提取到文字，扫描件暂不支持");
        }
        return split(text.replace("\r\n", "\n").replace('\r', '\n').replace("﻿", ""));
    }

    public void assertSupported(String fileName) {
        if (fileName == null || !List.of("txt", "md", "pdf").contains(extension(fileName))) {
            throw new IllegalArgumentException("仅支持 txt、md、pdf 文件");
        }
    }

    private String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException exception) {
            throw new IllegalArgumentException("文件不是 UTF-8 编码");
        }
    }

    private String readPdf(byte[] bytes) {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            return new PDFTextStripper().getText(document);
        } catch (Exception exception) {
            throw new IllegalArgumentException("PDF 解析失败，请确认是文字版 PDF");
        }
    }

    /**
     * 按 Markdown 标题和中文“第X章/节”切章节；同一章节过长时再按句子边界切分。
     */
    private List<ParsedChunk> split(String text) {
        List<ParsedChunk> chunks = new ArrayList<>();
        String[] headings = new String[6];
        String path = "";
        StringBuilder section = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            Matcher matcher = MARKDOWN_HEADING.matcher(line);
            boolean markdownHeading = matcher.matches();
            boolean chineseHeading = CHINESE_HEADING.matcher(line.trim()).matches();
            if (markdownHeading || chineseHeading) {
                emit(chunks, path, section.toString());
                section.setLength(0);
                int level = markdownHeading ? matcher.group(1).length() : 1;
                headings[level - 1] = markdownHeading ? matcher.group(2).trim() : line.trim();
                Arrays.fill(headings, level, headings.length, null);
                path = String.join(" / ", Arrays.stream(headings).filter(value -> value != null).toList());
            }
            section.append(line).append('\n');
        }
        emit(chunks, path, section.toString());
        if (chunks.isEmpty()) {
            throw new IllegalArgumentException("没有可检索的正文");
        }
        return chunks;
    }

    /** 单段 600 至 1000 字符，尽量在换行或句末切分。 */
    /**
     * 把章节正文切成 600~1000 字的片段，尽量在换行或句末断开，不跨章节合并短尾段。
     */
    private void emit(List<ParsedChunk> chunks, String path, String source) {
        String body = source.trim();
        int start = 0;
        while (start < body.length()) {
            int end = Math.min(start + 1000, body.length());
            if (end < body.length()) {
                int boundary = -1;
                for (int i = end - 1; i >= start + 600; i--) {
                    if ("\n。！？；.!?;".indexOf(body.charAt(i)) >= 0) {
                        boundary = i + 1;
                        break;
                    }
                }
                if (boundary > 0) {
                    end = boundary;
                }
            }
            String content = body.substring(start, end).trim();
            if (!content.isEmpty()) {
                if (chunks.size() >= MAX_CHUNKS) {
                    throw new IllegalArgumentException("片段超过 2000 条");
                }
                chunks.add(new ParsedChunk(path, content));
            }
            start = end;
        }
    }

    private static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public record ParsedChunk(String sectionPath, String content) {
    }
}
