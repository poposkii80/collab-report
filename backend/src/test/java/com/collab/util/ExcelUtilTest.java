package com.collab.util;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * ExcelUtil 单元测试：验证模板解析与多表合并逻辑
 */
class ExcelUtilTest {

    private byte[] buildWorkbook(String companyCell) throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            Sheet sheet = wb.createSheet("Sheet1");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("指标名称");
            header.createCell(1).setCellValue("数值");
            header.createCell(2).setCellValue("备注");

            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("营业收入");
            row.createCell(1).setCellValue(1000.5);
            row.createCell(2).setCellValue(companyCell);

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            wb.write(baos);
            return baos.toByteArray();
        }
    }

    @Test
    void testReadRows() throws Exception {
        byte[] data = buildWorkbook("测试");
        List<Map<String, Object>> rows = ExcelUtil.readRows(new ByteArrayInputStream(data));
        assertEquals(1, rows.size());
        assertEquals("营业收入", rows.get(0).get("指标名称"));
        assertEquals("1000.5", rows.get(0).get("数值"));
        assertEquals("测试", rows.get(0).get("备注"));
    }

    @Test
    void testMergeWorkbooks() throws Exception {
        byte[] b1 = buildWorkbook("北京");
        byte[] b2 = buildWorkbook("上海");

        List<InputStreamHolder> holders = List.of(
                new InputStreamHolder(b1), new InputStreamHolder(b2));
        // 由于 ExcelUtil.mergeWorkbooks 消费 InputStream，需新建流
        byte[] merged = ExcelUtil.mergeWorkbooks(
                List.of(new ByteArrayInputStream(b1), new ByteArrayInputStream(b2)),
                List.of("北京分公司", "上海分公司"));

        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(merged))) {
            Sheet sheet = wb.getSheetAt(0);
            // 表头 + 2 数据行
            assertEquals(3, sheet.getLastRowNum() + 1);
            // 表头第一列应为「填报单位」
            assertEquals("填报单位", sheet.getRow(0).getCell(0).getStringCellValue());
            // 数据行第一列为单位名
            assertEquals("北京分公司", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("上海分公司", sheet.getRow(2).getCell(0).getStringCellValue());
        }
    }

    static class InputStreamHolder {
        final byte[] data;
        InputStreamHolder(byte[] data) { this.data = data; }
    }
}
