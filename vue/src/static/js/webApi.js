// Vue 只请求同源 Java 接口，登录令牌由 HttpOnly Cookie 携带。
export function fileData(file) {
  if (!file || !file.size || file.size > 20 * 1024 ** 2)
    throw Error("请上传不超过 20 MB 的非空文件");
  return { filename: file.name, file };
}

// 上传同业务表单一起提交。主图、标签、发票与多张外箱标均保留原始二进制。
function multipart(payload) {
  const { file, label, files, ...data } = payload;
  if (!file && !label?.file && !files?.length) return null;
  const form = new FormData();
  form.append(
    "payload",
    new Blob([JSON.stringify(data)], { type: "application/json" }),
  );
  if (file) form.append("file", file);
  if (label?.file) form.append("label", label.file);
  for (const item of files || []) form.append("files", item.file);
  return form;
}

export async function webApi(path, payload, onExpired) {
  const form = payload && multipart(payload);
  const options = { cache: "no-store", credentials: "same-origin" };
  if (payload) {
    options.method = "POST";
    options.headers = { "X-Daimai": "1" };
    if (!form) options.headers["Content-Type"] = "application/json";
    options.body = form || JSON.stringify(payload);
  }
  const response = await fetch(
    "/api/" + (form ? "attach/" : "") + path,
    options,
  );
  const result = await response.json().catch(() => ({}));
  if (response.status === 401) onExpired();
  if (!response.ok || result.code !== 200)
    throw Error(
      result.msg ||
        (response.status === 413
          ? "上传文件过大"
          : "服务暂时不可用，请稍后重试"),
    );
  return result.data;
}
