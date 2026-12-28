package in.lakshayajain.moneymanager.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Every request here is a small piece of JSON (photos go straight to Cloudinary), so large bodies are refused. */
@Component
public class BodySizeFilter extends OncePerRequestFilter {

    static final int MAX_BYTES = 64 * 1024;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BYTES) {
            response.setStatus(413);
            response.setContentType("application/json");
            response.getWriter().write("{\"status\":413,\"errorCode\":\"REQUEST_TOO_LARGE\",\"message\":\"That request is too large\"}");
            return;
        }
        // A request sent in pieces does not say its length, so it is counted while it is read.
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override
            public ServletInputStream getInputStream() throws IOException {
                return limit(super.getInputStream());
            }
        }, response);
    }

    private static ServletInputStream limit(ServletInputStream in) {
        return new ServletInputStream() {
            private int count;

            private void add(int bytes) throws IOException {
                count += bytes;
                if (count > MAX_BYTES) {
                    throw new IOException("Request body is too large");
                }
            }

            @Override
            public int read() throws IOException {
                int b = in.read();
                if (b >= 0) {
                    add(1);
                }
                return b;
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                int read = in.read(buffer, offset, length);
                if (read > 0) {
                    add(read);
                }
                return read;
            }

            @Override
            public boolean isFinished() {
                return in.isFinished();
            }

            @Override
            public boolean isReady() {
                return in.isReady();
            }

            @Override
            public void setReadListener(ReadListener listener) {
                in.setReadListener(listener);
            }
        };
    }
}
