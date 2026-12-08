import React, { useEffect, useState } from "react";
import { authApi } from "../api/authApi";
import { useAuth } from "../auth/AuthContext";
import { useToast } from "../ui/feedback";
import { PageHeader } from "../ui/components";
import { box, btnPrimary, input, label } from "../ui/theme";

const ROLE_LABELS = { BQT_ADMIN: "Quản trị viên" };

function Field({ id, text, hint, children }) {
  return (
    <div style={{ marginBottom: 14 }}>
      <label htmlFor={id} style={label}>{text}</label>
      {children}
      {hint && <div style={{ marginTop: 4, fontSize: 12.5, color: "#64748b" }}>{hint}</div>}
    </div>
  );
}

export default function ProfilePage() {
  const { user, setUser } = useAuth();
  const toast = useToast();
  const [profile, setProfile] = useState({ fullName: "", email: "", phone: "" });
  const [passwords, setPasswords] = useState({ currentPassword: "", newPassword: "", confirm: "" });
  const [saving, setSaving] = useState(false);
  const [changing, setChanging] = useState(false);

  useEffect(() => {
    if (user) {
      setProfile({ fullName: user.fullName || "", email: user.email || "", phone: user.phone || "" });
    }
  }, [user]);

  const handleProfileSave = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const updated = await authApi.updateProfile(profile);
      setUser(updated);
      toast.success("Đã cập nhật hồ sơ");
    } catch (err) {
      toast.error(err.response?.data?.message || "Không cập nhật được hồ sơ");
    } finally {
      setSaving(false);
    }
  };

  const handlePasswordChange = async (e) => {
    e.preventDefault();
    if (passwords.newPassword !== passwords.confirm) {
      toast.error("Mật khẩu nhập lại không khớp");
      return;
    }
    setChanging(true);
    try {
      await authApi.changePassword({ currentPassword: passwords.currentPassword, newPassword: passwords.newPassword });
      setPasswords({ currentPassword: "", newPassword: "", confirm: "" });
      toast.success("Đã đổi mật khẩu");
    } catch (err) {
      toast.error(err.response?.data?.message || "Không đổi được mật khẩu");
    } finally {
      setChanging(false);
    }
  };

  const name = user?.fullName || user?.username || "";
  const set = (key) => (e) => setProfile({ ...profile, [key]: e.target.value });

  return (
    <div style={{ maxWidth: 1000 }}>
      <PageHeader title="Hồ sơ cá nhân" subtitle="Cập nhật thông tin liên hệ và mật khẩu đăng nhập của bạn." />

      <div style={{ display: "grid", gridTemplateColumns: "repeat(auto-fit, minmax(320px, 1fr))", gap: 16, alignItems: "start" }}>
        <form style={box} onSubmit={handleProfileSave}>
          <div style={{ display: "flex", alignItems: "center", gap: 14, marginBottom: 20 }}>
            <span className="avatar" style={{ width: 52, height: 52, fontSize: 20 }}>{name.charAt(0).toUpperCase()}</span>
            <div>
              <div style={{ fontWeight: 600, fontSize: 16 }}>{name}</div>
              <div style={{ fontSize: 13, color: "#64748b" }}>
                @{user?.username} · {ROLE_LABELS[user?.role] || user?.role}
              </div>
            </div>
          </div>

          <h3 style={{ marginTop: 0 }}>Thông tin cá nhân</h3>
          <Field id="fullName" text="Họ và tên">
            <input id="fullName" style={input} required value={profile.fullName} onChange={set("fullName")} />
          </Field>
          <Field id="email" text="Email">
            <input id="email" style={input} type="email" value={profile.email} onChange={set("email")} />
          </Field>
          <Field id="phone" text="Số điện thoại">
            <input id="phone" style={input} value={profile.phone} onChange={set("phone")} />
          </Field>
          <button type="submit" style={btnPrimary} disabled={saving}>{saving ? "Đang lưu..." : "Lưu thay đổi"}</button>
        </form>

        <form style={box} onSubmit={handlePasswordChange}>
          <h3 style={{ marginTop: 0 }}>Đổi mật khẩu</h3>
          <Field id="currentPassword" text="Mật khẩu hiện tại">
            <input id="currentPassword" style={input} type="password" autoComplete="current-password" required
              value={passwords.currentPassword} onChange={(e) => setPasswords({ ...passwords, currentPassword: e.target.value })} />
          </Field>
          <Field id="newPassword" text="Mật khẩu mới" hint="Ít nhất 6 ký tự.">
            <input id="newPassword" style={input} type="password" autoComplete="new-password" minLength={6} required
              value={passwords.newPassword} onChange={(e) => setPasswords({ ...passwords, newPassword: e.target.value })} />
          </Field>
          <Field id="confirmPassword" text="Nhập lại mật khẩu mới">
            <input id="confirmPassword" style={input} type="password" autoComplete="new-password" minLength={6} required
              value={passwords.confirm} onChange={(e) => setPasswords({ ...passwords, confirm: e.target.value })} />
          </Field>
          <button type="submit" style={btnPrimary} disabled={changing}>{changing ? "Đang đổi..." : "Đổi mật khẩu"}</button>
        </form>
      </div>
    </div>
  );
}
