package mchorse.bbs_mod.settings.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.mcp.McpHarnessInstaller;
import mchorse.bbs_mod.mcp.McpManager;
import mchorse.bbs_mod.mcp.McpServer;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

import java.security.SecureRandom;
import java.util.Collections;
import java.util.List;

/**
 * Custom settings UI row for MCP server status, token regeneration, clipboard templates, and harness auto-installers.
 */
public class UIMcpSettingsRow implements UISettingsLayout.IValueRow
{
    private static final SecureRandom RANDOM = new SecureRandom();


    @Override
    public List<BaseValue> getValues()
    {
        return Collections.singletonList(BBSSettings.mcpToken);
    }


    @Override
    public List<UIElement> create(UIElement ui)
    {
        McpServer server = McpManager.getInstance().getServer();
        int port = server.isRunning() ? server.getPort() : BBSSettings.mcpPort.get();
        IKey statusKey = server.isRunning()
            ? UIKeys.MCP_STATUS_RUNNING.format(port)
            : UIKeys.MCP_STATUS_STOPPED;

        UILabel statusLabel = UI.label(statusKey, 0).labelAnchor(0, 0.5F);
        UILabel feedbackLabel = UI.label(IKey.EMPTY, 0).labelAnchor(0, 0.5F);

        UIButton regenBtn = new UIButton(UIKeys.MCP_REGENERATE_TOKEN, (b) ->
        {
            String token = generateToken();
            BBSSettings.mcpToken.set(token);
            McpManager.getInstance().syncWithSettings();
            feedbackLabel.label = IKey.constant("Token updated (" + token.substring(0, 8) + "...)");
        });

        UIButton copyConfigBtn = new UIButton(UIKeys.MCP_COPY_CONFIG, (b) ->
        {
            int p = server.isRunning() ? server.getPort() : BBSSettings.mcpPort.get();
            Window.setClipboard(McpHarnessInstaller.buildGenericConfigJson(p, BBSSettings.mcpToken.get()));
            feedbackLabel.label = UIKeys.MCP_COPIED;
        });

        UIButton copyPromptBtn = new UIButton(UIKeys.MCP_COPY_PROMPT, (b) ->
        {
            int p = server.isRunning() ? server.getPort() : BBSSettings.mcpPort.get();
            Window.setClipboard(McpHarnessInstaller.buildPromptTemplate(p, BBSSettings.mcpToken.get()));
            feedbackLabel.label = UIKeys.MCP_COPIED;
        });

        UIElement actionsRow = UI.row(4, 0, 20, regenBtn, copyConfigBtn, copyPromptBtn);

        UIButton ompBtn = createInstallButton(McpHarnessInstaller.Harness.OMP, UIKeys.MCP_INSTALL_OMP, feedbackLabel);
        UIButton opencodeBtn = createInstallButton(McpHarnessInstaller.Harness.OPENCODE, UIKeys.MCP_INSTALL_OPENCODE, feedbackLabel);
        UIButton claudeBtn = createInstallButton(McpHarnessInstaller.Harness.CLAUDE_CODE, UIKeys.MCP_INSTALL_CLAUDE, feedbackLabel);
        UIButton antigravityBtn = createInstallButton(McpHarnessInstaller.Harness.ANTIGRAVITY, UIKeys.MCP_INSTALL_ANTIGRAVITY, feedbackLabel);

        UILabel installLabel = UI.label(UIKeys.MCP_AUTO_INSTALL, 0).labelAnchor(0, 0.5F);
        UIElement installRow = UI.row(4, 0, 20, ompBtn, opencodeBtn, claudeBtn, antigravityBtn);

        return List.of(statusLabel, actionsRow, installLabel, installRow, feedbackLabel);
    }


    private static UIButton createInstallButton(McpHarnessInstaller.Harness harness, IKey label, UILabel feedbackLabel)
    {
        int port = BBSSettings.mcpPort.get();
        String token = BBSSettings.mcpToken.get();
        boolean installed = McpHarnessInstaller.isInstalled(harness, port, token);
        IKey initialLabel = installed ? IKey.constant(label.get() + " [" + UIKeys.MCP_INSTALLED.get() + "]") : label;

        return new UIButton(initialLabel, (b) ->
        {
            int p = BBSSettings.mcpPort.get();
            String tok = BBSSettings.mcpToken.get();
            McpHarnessInstaller.InstallResult res = McpHarnessInstaller.install(harness, p, tok);

            if (res.success())
            {
                b.label = IKey.constant(label.get() + " [" + UIKeys.MCP_INSTALLED.get() + "]");
                String msg = res.backupPath() != null
                    ? res.message() + " (backup: " + res.backupPath().getFileName() + ")"
                    : res.message();
                feedbackLabel.label = IKey.constant(msg);
            }
            else
            {
                feedbackLabel.label = IKey.constant(res.message());
            }
        });
    }


    private static String generateToken()
    {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(bytes.length * 2);

        for (byte b : bytes)
        {
            sb.append(String.format("%02x", b));
        }

        return sb.toString();
    }
}
