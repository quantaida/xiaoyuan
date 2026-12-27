package com.quantaida.campus.common;

import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

public final class ExcelUtils {
    private ExcelUtils() {
    }

    public static String fileName(String module, LocalDateTime time) {
        return module + "_" + time.format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm")) + ".xlsx";
    }

    public static byte[] build(List<String> headers, List<List<Object>> rows) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("数据");
            CellStyle headStyle = wb.createCellStyle();
            Font font = wb.createFont();
            font.setBold(true);
            headStyle.setFont(font);
            headStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Row head = sheet.createRow(0);
            for (int i = 0; i < headers.size(); i++) {
                Cell c = head.createCell(i);
                c.setCellValue(headers.get(i));
                c.setCellStyle(headStyle);
                sheet.setColumnWidth(i, 18 * 256);
            }
            int r = 1;
            for (List<Object> row : rows) {
                Row rr = sheet.createRow(r++);
                for (int i = 0; i < row.size(); i++) {
                    Object v = row.get(i);
                    Cell c = rr.createCell(i);
                    if (v instanceof Number n) {
                        c.setCellValue(n.doubleValue());
                    } else {
                        c.setCellValue(v == null ? "" : String.valueOf(v));
                    }
                }
            }
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("导出文件生成失败", e);
        }
    }

    public static void writeResponse(HttpServletResponse response, String module, List<String> headers, List<List<Object>> rows) {
        try {
            byte[] bytes = build(headers, rows);
            String name = fileName(module, LocalDateTime.now());
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20"));
            response.setHeader("X-Export-File-Name", URLEncoder.encode(name, StandardCharsets.UTF_8));
            response.getOutputStream().write(bytes);
            response.getOutputStream().flush();
        } catch (Exception e) {
            throw new IllegalStateException("导出失败", e);
        }
    }

    /** 写入本地文件（异步导出任务使用）。 */
    public static void writeFile(java.nio.file.Path file, String module, List<String> headers, List<List<Object>> rows) {
        try {
            byte[] bytes = build(headers, rows);
            java.nio.file.Files.write(file, bytes);
        } catch (Exception e) {
            throw new IllegalStateException("导出文件写入失败", e);
        }
    }

    /** 解析上传的 xlsx：返回每个数据行的单元格文本（不含表头） */
    public static List<List<String>> parse(MultipartFile file, int maxRows) {
        List<List<String>> result = new ArrayList<>();
        try (Workbook wb = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = wb.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                if (result.size() >= maxRows) {
                    break;
                }
                Row row = sheet.getRow(i);
                if (row == null) {
                    continue;
                }
                List<String> cells = new ArrayList<>();
                for (int j = 0; j < 20; j++) {
                    Cell c = row.getCell(j);
                    cells.add(c == null ? "" : formatter.formatCellValue(c).trim());
                }
                result.add(cells);
            }
            return result;
        } catch (Exception e) {
            throw BizException.of("导入文件解析失败，请使用模板文件");
        }
    }
}
