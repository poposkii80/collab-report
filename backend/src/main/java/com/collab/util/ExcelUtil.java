package com.collab.util;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Excel 工具：解析模板、合并下载、从 JSON 重建 Excel
 */
public class ExcelUtil {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 读取模板表头（List<String>）。
     * 智能识别：若第一行只有单个非空单元格（典型的标题行，如「平台使用问题收集」），
     * 则跳过该行，改用下一行作为表头。
     */
    public static List<String> readHeaders(InputStream inputStream) {
        List<String> headers = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            int headerRowIdx = findHeaderRowIndex(sheet);
            if (headerRowIdx < 0) return headers;
            Row headerRow = sheet.getRow(headerRowIdx);
            for (Cell cell : headerRow) {
                headers.add(getCellString(cell));
            }
        } catch (Exception e) {
            throw new RuntimeException("读取 Excel 表头失败：" + e.getMessage(), e);
        }
        return headers;
    }

    /**
     * 读取模板标题行文本（第一行，若为单单元格标题行则返回其文本，否则返回空串）。
     */
    public static String readTitle(InputStream inputStream) {
        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            Row firstRow = sheet.getRow(0);
            if (firstRow == null) return "";
            int nonEmpty = 0;
            String title = "";
            for (Cell cell : firstRow) {
                String v = getCellString(cell).trim();
                if (!v.isEmpty()) {
                    nonEmpty++;
                    if (title.isEmpty()) title = v;
                }
            }
            // 只有单个非空单元格，才视为标题行
            return nonEmpty == 1 ? title : "";
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * 读取模板列宽（Map<列索引0基, 字符宽度>），用于合并时保持原布局。
     * 仅记录自定义过宽度的列。
     */
    public static Map<Integer, Float> readColumnWidths(InputStream inputStream) {
        Map<Integer, Float> widths = new LinkedHashMap<>();
        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            for (int c = 0; c < 256; c++) {
                int w = sheet.getColumnWidth(c);
                // POI 宽度单位为 1/256 字符；默认宽度约 2048（8字符）或 2304（9字符）
                // 只有当列宽明显偏离默认时才记录（视为用户自定义）
                if (w != sheet.getDefaultColumnWidth() * 256) {
                    widths.put(c, w / 256.0f);
                }
            }
        } catch (Exception e) {
            // 读取列宽失败不阻断，返回空
        }
        return widths;
    }

    /**
     * 定位表头所在行：跳过开头的纯标题行（只有一个非空单元格的行）。
     * 返回表头行号（0 基），找不到返回 -1。
     */
    private static int findHeaderRowIndex(Sheet sheet) {
        for (int r = 0; r <= Math.min(sheet.getLastRowNum(), 5); r++) {
            Row row = sheet.getRow(r);
            if (row == null) continue;
            int nonEmpty = 0;
            for (Cell cell : row) {
                if (cell != null && !getCellString(cell).trim().isEmpty()) {
                    nonEmpty++;
                }
            }
            // 只有单个非空单元格，视为标题行，跳过
            if (nonEmpty <= 1) continue;
            return r;
        }
        // 兜底：返回第一行
        return sheet.getLastRowNum() >= 0 ? 0 : -1;
    }

    /**
     * 读取模板的表格结构（表头 + 各单元格数据），转为 JSON 友好的结构。
     */
    public static List<Map<String, Object>> readRows(InputStream inputStream) {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(0);
            if (headerRow == null) return rows;
            List<String> headers = new ArrayList<>();
            for (Cell cell : headerRow) {
                headers.add(getCellString(cell));
            }
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                Map<String, Object> map = new LinkedHashMap<>();
                for (int c = 0; c < headers.size(); c++) {
                    Cell cell = row.getCell(c);
                    map.put(headers.get(c), getCellString(cell));
                }
                rows.add(map);
            }
        } catch (Exception e) {
            throw new RuntimeException("读取 Excel 失败：" + e.getMessage(), e);
        }
        return rows;
    }

    /**
     * 将多个填报的 Excel 合并到一个新工作簿（文件模式）。
     * 合并规则：第一个 sheet 作为模板表头，后续每份填报数据按行追加，
     * 并在每行前加一列「填报单位」用于区分来源。
     */
    public static byte[] mergeWorkbooks(List<InputStream> streams, List<String> companyNames) {
        try (XSSFWorkbook merged = new XSSFWorkbook()) {
            Sheet outSheet = merged.createSheet("合并结果");
            List<String> headers = null;
            int rowIdx = 0;
            for (int i = 0; i < streams.size(); i++) {
                try (Workbook wb = WorkbookFactory.create(streams.get(i))) {
                    Sheet sheet = wb.getSheetAt(0);
                    Row headerRow = sheet.getRow(0);
                    if (headerRow == null) continue;
                    if (headers == null) {
                        headers = new ArrayList<>();
                        headers.add("填报单位");
                        for (Cell cell : headerRow) {
                            headers.add(getCellString(cell));
                        }
                        Row outHeader = outSheet.createRow(rowIdx++);
                        for (int c = 0; c < headers.size(); c++) {
                            outHeader.createCell(c).setCellValue(headers.get(c));
                        }
                    }
                    String companyName = companyNames.get(i);
                    for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                        Row srcRow = sheet.getRow(r);
                        if (srcRow == null) continue;
                        Row outRow = outSheet.createRow(rowIdx++);
                        outRow.createCell(0).setCellValue(companyName);
                        for (int c = 1; c < headers.size(); c++) {
                            Cell srcCell = srcRow.getCell(c - 1);
                            outRow.createCell(c).setCellValue(getCellString(srcCell));
                        }
                    }
                }
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            merged.write(baos);
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("合并 Excel 失败：" + e.getMessage(), e);
        }
    }

    /**
     * 从表头 + 二维数据 JSON 生成单个填报的 Excel。
     * 数据格式：二维数组，每行是一个数组（与表头列数对应）。
     */
    public static byte[] buildWorkbook(List<String> headers, List<List<String>> rows) {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("填报数据");
            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < headers.size(); c++) {
                headerRow.createCell(c).setCellValue(headers.get(c));
            }
            int r = 1;
            for (List<String> row : rows) {
                Row dataRow = sheet.createRow(r++);
                for (int c = 0; c < row.size(); c++) {
                    dataRow.createCell(c).setCellValue(row.get(c) == null ? "" : row.get(c));
                }
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("生成 Excel 失败：" + e.getMessage(), e);
        }
    }

    /**
     * 从多个填报的 JSON 数据（二维数组）合并生成 Excel。
     * 每份数据前加「填报单位」列。支持标题行（title 非空时先输出标题行）。
     * columnWidths 为模板列宽（列索引0基 -> 字符宽度），用于保持原模板布局。
     */
    public static byte[] mergeFromJson(List<String> headers,
                                       List<String> companyNames,
                                       List<List<List<String>>> allRows,
                                       String title,
                                       Map<Integer, Float> columnWidths) {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("合并结果");
            int rowIdx = 0;

            // 样式：标题居中加粗、表头加粗居中
            CellStyle titleStyle = wb.createCellStyle();
            titleStyle.setAlignment(HorizontalAlignment.CENTER);
            titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            Font titleFont = wb.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 14);
            titleStyle.setFont(titleFont);

            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setAlignment(HorizontalAlignment.CENTER);
            headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Font headerFont = wb.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);

            // 标题行
            if (title != null && !title.trim().isEmpty()) {
                Row titleRow = sheet.createRow(rowIdx++);
                int titleCols = Math.max(1, headers.size() + 1);
                Cell titleCell = titleRow.createCell(0);
                titleCell.setCellValue(title);
                titleCell.setCellStyle(titleStyle);
                for (int c = 1; c < titleCols; c++) {
                    Cell cell = titleRow.createCell(c);
                    cell.setCellStyle(titleStyle);
                }
                sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(
                        0, 0, 0, titleCols - 1));
            }
            // 表头
            Row headerRow = sheet.createRow(rowIdx++);
            Cell companyHeader = headerRow.createCell(0);
            companyHeader.setCellValue("填报单位");
            companyHeader.setCellStyle(headerStyle);
            for (int c = 0; c < headers.size(); c++) {
                Cell cell = headerRow.createCell(c + 1);
                cell.setCellValue(headers.get(c));
                cell.setCellStyle(headerStyle);
            }
            // 数据
            for (int i = 0; i < allRows.size(); i++) {
                String companyName = companyNames.get(i);
                for (List<String> row : allRows.get(i)) {
                    Row dataRow = sheet.createRow(rowIdx++);
                    dataRow.createCell(0).setCellValue(companyName);
                    for (int c = 0; c < row.size(); c++) {
                        dataRow.createCell(c + 1).setCellValue(row.get(c) == null ? "" : row.get(c));
                    }
                }
            }
            // 应用模板列宽（第 0 列是新增的「填报单位」列，模板列宽偏移 1 列）
            // 第 0 列给一个固定宽度
            sheet.setColumnWidth(0, 12 * 256);
            if (columnWidths != null) {
                for (Map.Entry<Integer, Float> e : columnWidths.entrySet()) {
                    int srcCol = e.getKey();
                    float width = e.getValue();
                    if (width > 0) {
                        sheet.setColumnWidth(srcCol + 1, (int) (width * 256));
                    }
                }
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            return baos.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("合并 Excel 失败：" + e.getMessage(), e);
        }
    }

    /** 解析二维数组 JSON */
    public static List<List<String>> parseMatrixJson(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return MAPPER.readValue(json, new TypeReference<List<List<String>>>() {});
        } catch (Exception e) {
            throw new RuntimeException("解析填报数据失败：" + e.getMessage(), e);
        }
    }

    /** 解析表头 JSON */
    public static List<String> parseHeadersJson(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return MAPPER.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            throw new RuntimeException("解析表头失败：" + e.getMessage(), e);
        }
    }

    public static String toJson(Object obj) {
        try {
            return MAPPER.writeValueAsString(obj);
        } catch (Exception e) {
            throw new RuntimeException("序列化失败：" + e.getMessage(), e);
        }
    }

    private static String getCellString(Cell cell) {
        if (cell == null) return "";
        switch (cell.getCellType()) {
            case STRING:
                return cell.getStringCellValue();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toString();
                }
                double v = cell.getNumericCellValue();
                if (v == Math.floor(v) && !Double.isInfinite(v)) {
                    return String.valueOf((long) v);
                }
                return String.valueOf(v);
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            case FORMULA:
                try {
                    return cell.getStringCellValue();
                } catch (Exception e) {
                    return cell.getNumericCellValue() + "";
                }
            default:
                return "";
        }
    }
}
