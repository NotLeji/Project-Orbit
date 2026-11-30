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

import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Custom settings UI row for MCP server status, token regeneration, clipboard templates, and harness auto-installers.
 */
public class UIMcpSettingsRow implements UISettingsLayout.IValueRow
{
    private static final SecureRandom RANDOM = new SecureRandom();


    private static UIButton createInstallButton(McpHarnessInstaller.Harness harness, IKey label, UILabel feedbackLabel)
    {
        return new UIButton(label, (b) ->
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


    private static void updateInstallButtonLabel(UIButton btn, McpHarnessInstaller.Harness harness, IKey baseLabel)
    {
        int port = BBSSettings.mcpPort.get();
        String token = BBSSettings.mcpToken.get();
        boolean installed = McpHarnessInstaller.isInstalled(harness, port, token);
        btn.label = installed ? IKey.constant(baseLabel.get() + " [" + UIKeys.MCP_INSTALLED.get() + "]") : baseLabel;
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


    @Override
    public List<BaseValue> getValues()
    {
        return Collections.singletonList(BBSSettings.mcpDedicatedServerEnabled);
    }


    @Override
    public List<UIElement> create(UIElement ui)
    {
        List<UIElement> elements = new ArrayList<>();
        UISettingsOverlayPanel panel = ui instanceof UISettingsOverlayPanel overlay ? overlay : null;
        elements.addAll(UIValueMap.create(BBSSettings.mcpDedicatedServerEnabled, panel));

        UILabel statusLabel = UI.label(IKey.EMPTY, 0).labelAnchor(0, 0.5F);
        UILabel feedbackLabel = UI.label(IKey.EMPTY, 0).labelAnchor(0, 0.5F);

        UIButton ompBtn = createInstallButton(McpHarnessInstaller.Harness.OMP, UIKeys.MCP_INSTALL_OMP, feedbackLabel);
        UIButton opencodeBtn = createInstallButton(McpHarnessInstaller.Harness.OPENCODE, UIKeys.MCP_INSTALL_OPENCODE, feedbackLabel);
        UIButton claudeBtn = createInstallButton(McpHarnessInstaller.Harness.CLAUDE_CODE, UIKeys.MCP_INSTALL_CLAUDE, feedbackLabel);
        UIButton antigravityBtn = createInstallButton(McpHarnessInstaller.Harness.ANTIGRAVITY, UIKeys.MCP_INSTALL_ANTIGRAVITY, feedbackLabel);

        Runnable refresh = () ->
        {
            McpServer server = McpManager.getInstance().getServer();
            int port = server.isRunning() ? server.getPort() : BBSSettings.mcpPort.get();
            statusLabel.label = server.isRunning()
                ? UIKeys.MCP_STATUS_RUNNING.format(port)
                : UIKeys.MCP_STATUS_STOPPED;
            updateInstallButtonLabel(ompBtn, McpHarnessInstaller.Harness.OMP, UIKeys.MCP_INSTALL_OMP);
            updateInstallButtonLabel(opencodeBtn, McpHarnessInstaller.Harness.OPENCODE, UIKeys.MCP_INSTALL_OPENCODE);
            updateInstallButtonLabel(claudeBtn, McpHarnessInstaller.Harness.CLAUDE_CODE, UIKeys.MCP_INSTALL_CLAUDE);
            updateInstallButtonLabel(antigravityBtn, McpHarnessInstaller.Harness.ANTIGRAVITY, UIKeys.MCP_INSTALL_ANTIGRAVITY);
        };

        refresh.run();
        BBSSettings.mcpEnabled.postCallback((v, f) -> refresh.run());
        BBSSettings.mcpPort.postCallback((v, f) -> refresh.run());
        BBSSettings.mcpToken.postCallback((v, f) -> refresh.run());

        UIButton regenBtn = new UIButton(UIKeys.MCP_REGENERATE_TOKEN, (b) ->
        {
            String token = generateToken();
            BBSSettings.mcpToken.set(token);
            refresh.run();
            feedbackLabel.label = IKey.constant("Token updated (" + token.substring(0, 8) + "...)");
        });

        UIButton copyConfigBtn = new UIButton(UIKeys.MCP_COPY_CONFIG, (b) ->
        {
            McpServer server = McpManager.getInstance().getServer();
            int p = server.isRunning() ? server.getPort() : BBSSettings.mcpPort.get();
            Window.setClipboard(McpHarnessInstaller.buildGenericConfigJson(p, BBSSettings.mcpToken.get()));
            feedbackLabel.label = UIKeys.MCP_COPIED;
        });

        UIButton copyPromptBtn = new UIButton(UIKeys.MCP_COPY_PROMPT, (b) ->
        {
            McpServer server = McpManager.getInstance().getServer();
            int p = server.isRunning() ? server.getPort() : BBSSettings.mcpPort.get();
            Window.setClipboard(McpHarnessInstaller.buildPromptTemplate(p, BBSSettings.mcpToken.get()));
            feedbackLabel.label = UIKeys.MCP_COPIED;
        });

        UIButton copySkillPromptBtn = new UIButton(UIKeys.MCP_COPY_SKILL_PROMPT, (b) ->
        {
            try
            {
                Path skillDir = McpHarnessInstaller.exportSkillToSettings();
                Window.setClipboard(McpHarnessInstaller.buildSkillCopyPrompt(skillDir));
                feedbackLabel.label = UIKeys.MCP_SKILL_COPIED.format(skillDir.toString());
            }
            catch (Exception e)
            {
                feedbackLabel.label = IKey.constant("Failed to export skill: " + e.getMessage());
            }
        });

        elements.add(statusLabel);
        elements.add(regenBtn);
        elements.add(UI.row(4, 0, 20, copyConfigBtn, copyPromptBtn));
        elements.add(copySkillPromptBtn);
        elements.add(UI.label(UIKeys.MCP_AUTO_INSTALL, 0).labelAnchor(0, 0.5F));
        elements.add(UI.row(4, 0, 20, ompBtn, opencodeBtn));
        elements.add(UI.row(4, 0, 20, claudeBtn, antigravityBtn));
        elements.add(feedbackLabel);

        return elements;
    }
}
