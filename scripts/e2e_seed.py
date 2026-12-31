#!/usr/bin/env python3
"""Create local ClassPilot demo organizations, admins, and students through the REST API."""

import argparse
import csv
import getpass
import json
import os
import re
import secrets
import sys
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from datetime import datetime
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile


REPOSITORY_ROOT = Path(__file__).resolve().parents[1]
DEFAULT_BASE_URL = "http://localhost:8080"
XLSX_MIME = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
MAIN_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
DOC_REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
PKG_REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
CONTENT_NS = "http://schemas.openxmlformats.org/package/2006/content-types"
XML_NS = "http://www.w3.org/XML/1998/namespace"

ET.register_namespace("", MAIN_NS)
ET.register_namespace("r", DOC_REL_NS)


class ApiError(RuntimeError):
    pass


def xml_tag(namespace, name):
    return f"{{{namespace}}}{name}"


def column_name(number):
    result = ""
    while number:
        number, remainder = divmod(number - 1, 26)
        result = chr(65 + remainder) + result
    return result


def write_xlsx(csv_path, xlsx_path):
    with csv_path.open("r", encoding="utf-8-sig", newline="") as source:
        rows = list(csv.reader(source))
    if not rows:
        raise ValueError(f"CSV is empty: {csv_path}")

    worksheet = ET.Element(xml_tag(MAIN_NS, "worksheet"))
    sheet_data = ET.SubElement(worksheet, xml_tag(MAIN_NS, "sheetData"))
    for row_number, values in enumerate(rows, start=1):
        row_element = ET.SubElement(sheet_data, xml_tag(MAIN_NS, "row"), {"r": str(row_number)})
        for column_number, value in enumerate(values, start=1):
            cell = ET.SubElement(row_element, xml_tag(MAIN_NS, "c"), {
                "r": f"{column_name(column_number)}{row_number}",
                "t": "inlineStr",
            })
            inline_string = ET.SubElement(cell, xml_tag(MAIN_NS, "is"))
            text = ET.SubElement(inline_string, xml_tag(MAIN_NS, "t"))
            text.set(xml_tag(XML_NS, "space"), "preserve")
            text.text = value

    workbook = ET.Element(xml_tag(MAIN_NS, "workbook"))
    sheets = ET.SubElement(workbook, xml_tag(MAIN_NS, "sheets"))
    ET.SubElement(sheets, xml_tag(MAIN_NS, "sheet"), {
        "name": "Students",
        "sheetId": "1",
        xml_tag(DOC_REL_NS, "id"): "rId1",
    })

    package_relationships = ET.Element(xml_tag(PKG_REL_NS, "Relationships"))
    ET.SubElement(package_relationships, xml_tag(PKG_REL_NS, "Relationship"), {
        "Id": "rId1",
        "Type": "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument",
        "Target": "xl/workbook.xml",
    })
    workbook_relationships = ET.Element(xml_tag(PKG_REL_NS, "Relationships"))
    ET.SubElement(workbook_relationships, xml_tag(PKG_REL_NS, "Relationship"), {
        "Id": "rId1",
        "Type": "http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet",
        "Target": "worksheets/sheet1.xml",
    })
    content_types = ET.Element(xml_tag(CONTENT_NS, "Types"))
    ET.SubElement(content_types, xml_tag(CONTENT_NS, "Default"), {
        "Extension": "rels",
        "ContentType": "application/vnd.openxmlformats-package.relationships+xml",
    })
    ET.SubElement(content_types, xml_tag(CONTENT_NS, "Default"), {
        "Extension": "xml",
        "ContentType": "application/xml",
    })
    ET.SubElement(content_types, xml_tag(CONTENT_NS, "Override"), {
        "PartName": "/xl/workbook.xml",
        "ContentType": "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml",
    })
    ET.SubElement(content_types, xml_tag(CONTENT_NS, "Override"), {
        "PartName": "/xl/worksheets/sheet1.xml",
        "ContentType": "application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml",
    })

    with ZipFile(xlsx_path, "w", ZIP_DEFLATED) as workbook_file:
        workbook_file.writestr("[Content_Types].xml", ET.tostring(content_types, encoding="utf-8", xml_declaration=True))
        workbook_file.writestr("_rels/.rels", ET.tostring(package_relationships, encoding="utf-8", xml_declaration=True))
        workbook_file.writestr("xl/workbook.xml", ET.tostring(workbook, encoding="utf-8", xml_declaration=True))
        workbook_file.writestr(
            "xl/_rels/workbook.xml.rels",
            ET.tostring(workbook_relationships, encoding="utf-8", xml_declaration=True),
        )
        workbook_file.writestr(
            "xl/worksheets/sheet1.xml",
            ET.tostring(worksheet, encoding="utf-8", xml_declaration=True),
        )


def build_seed_files(
    run_id,
    output_dir,
    organization_count,
    schools_per_organization,
    students_per_school,
):
    run_code = re.sub(r"[^A-Z0-9]", "", run_id.upper())
    organizations = []
    institutions = []
    admins = []
    students = []

    for organization_number in range(1, organization_count + 1):
        organization_key = f"org-{organization_number}"
        organization_code = f"E2E-{run_code}-ORG{organization_number}"
        organizations.append({
            "organization_key": organization_key,
            "name": f"E2E {run_id} Organization {organization_number}",
            "code": organization_code,
        })
        org_admin_username = f"e2e_{run_code.lower()}_o{organization_number}_admin"
        admins.append({
            "role": "ORGANIZATION_ADMIN",
            "organization_key": organization_key,
            "institution_key": "",
            "username": org_admin_username,
            "email": f"{org_admin_username}@example.test",
            "display_name": f"E2E Organization {organization_number} Admin",
        })

        for institution_number in range(1, schools_per_organization + 1):
            institution_kind = "SCHOOL"
            institution_key = f"org-{organization_number}-institution-{institution_number}"
            label = "School"
            institution_code = f"E2E-{run_code}-O{organization_number}-I{institution_number}"
            class_code = f"E2E-{run_code}-C"
            institutions.append({
                "institution_key": institution_key,
                "organization_key": organization_key,
                "name": f"E2E {run_id} {label} {organization_number}-{institution_number}",
                "code": institution_code,
                "institution_type": institution_kind,
                "class_code": class_code,
                "class_name": f"E2E Grade 5 {run_id}",
                "division_code": "A",
                "division_name": "Division A",
                "division_codes": "A,B,C",
            })
            inst_admin_username = (
                f"e2e_{run_code.lower()}_o{organization_number}_i{institution_number}_admin"
            )
            admins.append({
                "role": "INSTITUTION_ADMIN",
                "organization_key": organization_key,
                "institution_key": institution_key,
                "username": inst_admin_username,
                "email": f"{inst_admin_username}@example.test",
                "display_name": f"E2E {label} {organization_number}-{institution_number} Admin",
            })

            for student_number in range(1, students_per_school + 1):
                phone = f"+1555{organization_number}{institution_number}{student_number:04d}"
                student_name = (
                    f"E2E {run_id} Org {organization_number} {label} "
                    f"{institution_number} Student {student_number:02d}"
                )
                students.append({
                    "institution_key": institution_key,
                    "student_name": student_name,
                    "email": (
                        f"e2e.{run_code.lower()}.o{organization_number}."
                        f"i{institution_number}.s{student_number:02d}@example.test"
                    ),
                    "class_code": class_code,
                    "division_code": "A",
                    "date_of_birth": f"2012-01-{student_number:02d}",
                    "gender": "Unspecified",
                    "general_register_number": (
                        f"E2E-{run_code}-O{organization_number}-I{institution_number}-S{student_number:02d}"
                    ),
                    "guardian_name": f"E2E Guardian {organization_number}-{institution_number}-{student_number:02d}",
                    "guardian_relationship": "Parent",
                    "guardian_phone": phone,
                    "guardian_email": "",
                    "caste_category": "",
                    "address_line_1": "1 E2E Test Lane",
                    "address_line_2": "",
                    "city": "Example City",
                    "state": "Example State",
                    "postal_code": "00000",
                    "country_code": "IN",
                })

    output_dir.mkdir(parents=True, exist_ok=True)
    write_csv(output_dir / "organizations.csv", organizations)
    write_csv(output_dir / "institutions.csv", institutions)
    write_csv(output_dir / "admins.csv", admins)
    students_csv = output_dir / "students.csv"
    write_csv(students_csv, students)

    workbook_dir = output_dir / "student-workbooks"
    workbook_dir.mkdir(exist_ok=True)
    workbooks = {}
    for institution in institutions:
        institution_students = [
            row for row in students if row["institution_key"] == institution["institution_key"]
        ]
        workbook_csv = workbook_dir / f"{institution['institution_key']}.csv"
        write_student_workbook_csv(workbook_csv, institution_students)
        workbook_path = workbook_dir / f"{institution['institution_key']}.xlsx"
        write_xlsx(workbook_csv, workbook_path)
        workbooks[institution["institution_key"]] = workbook_path

    return organizations, institutions, admins, students, workbooks


def write_seed_info(path, run_id, base_url, organizations, institutions, admins, students, status):
    organization_admins = sum(admin["role"] == "ORGANIZATION_ADMIN" for admin in admins)
    school_admins = sum(admin["role"] == "INSTITUTION_ADMIN" for admin in admins)
    lines = [
        f"ClassPilot local E2E seed — {run_id}",
        "",
        f"Status: {status}",
        f"Backend: {base_url}",
        f"Organizations: {len(organizations)}",
        f"Schools: {len(institutions)}",
        "Divisions per class: A, B, and C",
        f"Organization admins: {organization_admins}",
        f"School admins: {school_admins}",
        f"Students: {len(students)}",
        "",
        "Files:",
        "- organizations.csv: organization names, codes, and seed keys.",
        "- institutions.csv: school names, codes, class details, and divisions A/B/C.",
        "- admins.csv: admin account usernames, roles, emails, and scope keys.",
        "- students.csv: student and guardian import data for all schools; current students are assigned to Division A.",
        "- student-workbooks/: one CSV and XLSX import workbook per school.",
        "- admin-credentials.csv: shared generated-admin password and account usernames; keep private.",
        "- seed-results.json: created IDs and one-time student passwords; keep private.",
    ]
    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def student_headers():
    return [
        "student name",
        "email",
        "class code",
        "division code",
        "date of birth",
        "gender",
        "general register number",
        "caste category",
        "guardian name",
        "guardian relationship",
        "guardian phone",
        "guardian email",
        "address line 1",
        "address line 2",
        "city",
        "state",
        "postal code",
        "country code",
    ]


def write_student_workbook_csv(path, records):
    columns = [
        ("student name", "student_name"),
        ("email", "email"),
        ("class code", "class_code"),
        ("division code", "division_code"),
        ("date of birth", "date_of_birth"),
        ("gender", "gender"),
        ("general register number", "general_register_number"),
        ("caste category", "caste_category"),
        ("guardian name", "guardian_name"),
        ("guardian relationship", "guardian_relationship"),
        ("guardian phone", "guardian_phone"),
        ("guardian email", "guardian_email"),
        ("address line 1", "address_line_1"),
        ("address line 2", "address_line_2"),
        ("city", "city"),
        ("state", "state"),
        ("postal code", "postal_code"),
        ("country code", "country_code"),
    ]
    with path.open("w", encoding="utf-8-sig", newline="") as output:
        writer = csv.writer(output)
        writer.writerow(student_headers())
        for record in records:
            writer.writerow([record[key] for _, key in columns])


def write_csv(path, records, headers=None):
    path.parent.mkdir(parents=True, exist_ok=True)
    fields = headers or (list(records[0].keys()) if records else [])
    with path.open("w", encoding="utf-8-sig", newline="") as output:
        writer = csv.DictWriter(output, fieldnames=fields, extrasaction="ignore")
        writer.writeheader()
        writer.writerows(records)


def request_json(base_url, method, path, token=None, body=None, multipart_file=None, unwrap=True):
    headers = {"Accept": "application/json"}
    data = None
    if token:
        headers["Authorization"] = f"Bearer {token}"
    if body is not None:
        data = json.dumps(body).encode("utf-8")
        headers["Content-Type"] = "application/json"
    elif multipart_file is not None:
        boundary = "----ClassPilotE2ESeedBoundary"
        filename = multipart_file.name
        file_bytes = multipart_file.read_bytes()
        data = (
            f"--{boundary}\r\n"
            f'Content-Disposition: form-data; name="file"; filename="{filename}"\r\n'
            f"Content-Type: {XLSX_MIME}\r\n\r\n"
        ).encode("utf-8") + file_bytes + f"\r\n--{boundary}--\r\n".encode("utf-8")
        headers["Content-Type"] = f"multipart/form-data; boundary={boundary}"

    request = urllib.request.Request(
        base_url.rstrip("/") + path,
        data=data,
        headers=headers,
        method=method,
    )
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            raw = response.read()
    except urllib.error.HTTPError as error:
        detail = error.read().decode("utf-8", errors="replace")
        raise ApiError(f"{method} {path} returned HTTP {error.code}: {detail}") from error
    except urllib.error.URLError as error:
        raise ApiError(f"{method} {path} could not reach the backend: {error.reason}") from error

    if not raw:
        return None
    try:
        payload = json.loads(raw.decode("utf-8"))
    except json.JSONDecodeError as error:
        raise ApiError(f"{method} {path} returned a non-JSON response") from error
    if isinstance(payload, dict) and payload.get("success") is False:
        raise ApiError(f"{method} {path} failed: {payload}")
    return payload.get("data", payload) if unwrap and isinstance(payload, dict) else payload


def login(base_url, username, password):
    result = request_json(base_url, "POST", "/api/v1/auth/login", body={
        "username": username,
        "password": password,
    })
    token = result.get("token") if isinstance(result, dict) else None
    if not token:
        raise ApiError(f"Login succeeded without returning a bearer token for {username}")
    return token


def submit_and_review_role(base_url, requester_token, reviewer_token, org_id, role, institution_id=None):
    request_body = {
        "organizationId": org_id,
        "role": role,
        "message": "Local E2E seed account.",
    }
    if institution_id:
        request_body["institutionId"] = institution_id
    role_request = request_json(
        base_url, "POST", "/api/v1/role-requests", token=requester_token, body=request_body,
    )
    if not role_request or not role_request.get("id") or role_request.get("version") is None:
        raise ApiError(f"Role request response is missing id/version: {role_request}")
    return request_json(
        base_url,
        "POST",
        f"/api/v1/role-requests/{urllib.parse.quote(role_request['id'], safe='')}/review",
        token=reviewer_token,
        body={
            "decision": "APPROVE",
            "message": "Approved for local E2E test data.",
            "expectedVersion": role_request["version"],
        },
    )


def register_admin(base_url, admin, password):
    return request_json(base_url, "POST", "/api/v1/auth/register", body={
        "username": admin["username"],
        "email": admin["email"],
        "displayName": admin["display_name"],
        "password": password,
    })


def check_local_url(base_url, allow_remote):
    parsed = urllib.parse.urlparse(base_url)
    if not parsed.scheme or not parsed.netloc:
        raise ValueError(f"Invalid base URL: {base_url}")
    local_hosts = {"localhost", "127.0.0.1", "::1"}
    if parsed.hostname not in local_hosts and not allow_remote:
        raise ValueError("The seed script only writes to localhost unless --allow-remote is specified.")


def store_report(path, report):
    path.write_text(json.dumps(report, indent=2, ensure_ascii=False), encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--base-url",
        default=os.environ.get("E2E_BASE_URL", DEFAULT_BASE_URL),
        help=f"Local backend URL (default: {DEFAULT_BASE_URL})",
    )
    parser.add_argument("--run-id", default=datetime.now().strftime("%y%m%d%H%M%S"))
    parser.add_argument("--organization-count", type=int, default=5)
    parser.add_argument("--schools-per-organization", type=int, default=3)
    parser.add_argument("--students-per-school", type=int, default=30)
    parser.add_argument(
        "--output-dir",
        type=Path,
        help="Seed output directory (default: build/e2e-seed/<run-id>)",
    )
    parser.add_argument(
        "--prepare-only",
        action="store_true",
        help="Generate CSVs and student XLSX files but do not call the API.",
    )
    parser.add_argument(
        "--allow-remote",
        action="store_true",
        help="Allow writing to a non-local base URL.",
    )
    parser.add_argument(
        "--generate-admin-password",
        action="store_true",
        help="Generate a random shared password for seeded admins and save it in the private output folder.",
    )
    args = parser.parse_args()

    if not re.fullmatch(r"[A-Za-z0-9-]{1,40}", args.run_id):
        raise ValueError("--run-id may contain only letters, digits, and hyphens.")
    if min(args.organization_count, args.schools_per_organization, args.students_per_school) < 1:
        raise ValueError("Organization, school, and student counts must all be at least 1.")
    output_dir = args.output_dir or (REPOSITORY_ROOT / "build" / "e2e-seed" / args.run_id)
    organizations, institutions, admins, students, workbooks = build_seed_files(
        args.run_id,
        output_dir,
        args.organization_count,
        args.schools_per_organization,
        args.students_per_school,
    )
    write_seed_info(
        output_dir / "seed-info.txt",
        args.run_id,
        args.base_url,
        organizations,
        institutions,
        admins,
        students,
        "Prepared; API records have not been created yet.",
    )
    print(f"CSV and XLSX seed files created in: {output_dir}")
    print(
        f"Plan: {len(organizations)} organizations, {len(institutions)} schools, "
        f"{sum(admin['role'] == 'ORGANIZATION_ADMIN' for admin in admins)} organization admins, "
        f"{sum(admin['role'] == 'INSTITUTION_ADMIN' for admin in admins)} institution admins, "
        f"{len(students)} students."
    )
    if args.prepare_only:
        return 0

    check_local_url(args.base_url, args.allow_remote)
    health = request_json(args.base_url, "GET", "/actuator/health", unwrap=False)
    if not isinstance(health, dict) or health.get("status") != "UP":
        raise ApiError(f"Backend health check did not report UP: {health}")

    admin_username = os.environ.get("CLASSPILOT_ADMIN_USERNAME", "platform-admin").strip()
    admin_password = os.environ.get("CLASSPILOT_ADMIN_PASSWORD") or getpass.getpass(
        f"Super Admin password for {admin_username}: "
    )
    user_password = os.environ.get("E2E_USER_PASSWORD")
    if not user_password and args.generate_admin_password:
        user_password = secrets.token_urlsafe(18)
    if not user_password:
        user_password = getpass.getpass("Password to use for the generated admin accounts: ")
    if not admin_username or not admin_password:
        raise ValueError("Set CLASSPILOT_ADMIN_USERNAME and CLASSPILOT_ADMIN_PASSWORD.")
    if len(user_password.encode("utf-8")) < 8 or len(user_password.encode("utf-8")) > 72:
        raise ValueError("E2E_USER_PASSWORD must be between 8 and 72 UTF-8 bytes.")
    write_csv(
        output_dir / "admin-credentials.csv",
        [
            {
                "role": admin["role"],
                "organization_key": admin["organization_key"],
                "institution_key": admin["institution_key"],
                "username": admin["username"],
                "email": admin["email"],
                "password": user_password,
            }
            for admin in admins
        ],
    )

    super_admin_token = login(args.base_url, admin_username, admin_password)
    report = {
        "runId": args.run_id,
        "baseUrl": args.base_url,
        "organizations": [],
        "institutions": [],
        "admins": [],
        "students": [],
    }
    report_path = output_dir / "seed-results.json"
    organization_ids = {}
    for organization in organizations:
        created = request_json(
            args.base_url,
            "POST",
            "/api/v1/organizations",
            token=super_admin_token,
            body={"name": organization["name"], "code": organization["code"]},
        )
        organization_ids[organization["organization_key"]] = created["id"]
        report["organizations"].append({
            **organization,
            "id": created["id"],
        })
        store_report(report_path, report)

    organization_admin_tokens = {}
    for admin in admins:
        if admin["role"] != "ORGANIZATION_ADMIN":
            continue
        org_id = organization_ids[admin["organization_key"]]
        registered = register_admin(args.base_url, admin, user_password)
        requester_token = login(args.base_url, admin["username"], user_password)
        approved = submit_and_review_role(
            args.base_url, requester_token, super_admin_token, org_id, admin["role"],
        )
        organization_admin_tokens[admin["organization_key"]] = login(
            args.base_url, admin["username"], user_password,
        )
        report["admins"].append({
            **admin,
            "userId": registered["id"],
            "roleRequestId": approved["id"],
        })
        store_report(report_path, report)

    institution_ids = {}
    for institution in institutions:
        org_key = institution["organization_key"]
        org_id = organization_ids[org_key]
        created = request_json(
            args.base_url,
            "POST",
            f"/api/v1/organizations/{urllib.parse.quote(org_id, safe='')}/institutions",
            token=organization_admin_tokens[org_key],
            body={
                "name": institution["name"],
                "code": institution["code"],
                "institutionType": institution["institution_type"],
            },
        )
        institution_ids[institution["institution_key"]] = created["id"]
        report["institutions"].append({
            **institution,
            "id": created["id"],
        })
        store_report(report_path, report)

    institution_admin_tokens = {}
    for admin in admins:
        if admin["role"] != "INSTITUTION_ADMIN":
            continue
        org_id = organization_ids[admin["organization_key"]]
        institution_id = institution_ids[admin["institution_key"]]
        registered = register_admin(args.base_url, admin, user_password)
        requester_token = login(args.base_url, admin["username"], user_password)
        approved = submit_and_review_role(
            args.base_url,
            requester_token,
            organization_admin_tokens[admin["organization_key"]],
            org_id,
            admin["role"],
            institution_id,
        )
        institution_admin_tokens[admin["institution_key"]] = login(
            args.base_url, admin["username"], user_password,
        )
        report["admins"].append({
            **admin,
            "userId": registered["id"],
            "roleRequestId": approved["id"],
        })
        store_report(report_path, report)

    for institution in institutions:
        institution_key = institution["institution_key"]
        institution_id = institution_ids[institution_key]
        token = institution_admin_tokens[institution_key]
        school_class = request_json(
            args.base_url,
            "POST",
            f"/api/v1/institutions/{urllib.parse.quote(institution_id, safe='')}/classes",
            token=token,
            body={"name": institution["class_name"], "code": institution["class_code"]},
        )
        for division_code in ("A", "B", "C"):
            request_json(
                args.base_url,
                "POST",
                f"/api/v1/classes/{urllib.parse.quote(school_class['id'], safe='')}/sections",
                token=token,
                body={"name": f"Division {division_code}", "code": division_code},
            )

        workbook_path = workbooks[institution_key]
        preview = request_json(
            args.base_url,
            "POST",
            f"/api/v1/institutions/{urllib.parse.quote(institution_id, safe='')}/students/import/preview",
            token=token,
            multipart_file=workbook_path,
        )
        if preview.get("invalidRows") != 0:
            raise ApiError(
                f"Student import preview for {institution_key} reported invalid rows: {preview}"
            )
        imported = request_json(
            args.base_url,
            "POST",
            f"/api/v1/institutions/{urllib.parse.quote(institution_id, safe='')}/students/import",
            token=token,
            multipart_file=workbook_path,
        )
        report["students"].append({
            "institutionKey": institution_key,
            "institutionId": institution_id,
            "importedCount": imported["importedCount"],
            "accounts": imported["students"],
        })
        store_report(report_path, report)
        print(f"Imported {imported['importedCount']} students into {institution['name']}.")

    report["summary"] = {
        "organizations": len(report["organizations"]),
        "institutions": len(report["institutions"]),
        "organizationAdmins": sum(admin["role"] == "ORGANIZATION_ADMIN" for admin in admins),
        "institutionAdmins": sum(admin["role"] == "INSTITUTION_ADMIN" for admin in admins),
        "students": sum(item["importedCount"] for item in report["students"]),
    }
    store_report(report_path, report)
    write_seed_info(
        output_dir / "seed-info.txt",
        args.run_id,
        args.base_url,
        organizations,
        institutions,
        admins,
        students,
        "Seed complete.",
    )
    print(f"Seed complete: {report['summary']}")
    print(f"IDs and one-time student passwords are in: {report_path}")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (ApiError, OSError, ValueError, KeyError) as error:
        print(f"E2E seed failed: {error}", file=sys.stderr)
        sys.exit(1)
